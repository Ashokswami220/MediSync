package com.example.medisync.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

data class JpegPageData(
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int
)

data class PdfPlacement(
    val left: Double,
    val bottom: Double,
    val width: Double,
    val height: Double
)

data class GeneratedPdfResult(
    val file: File,
    val pageCount: Int,
    val sizeBytes: Long
)

/**
 * Converts up to 5 images into a compact, sharp multi-page PDF 1.4 document by embedding
 * JPEG streams directly as `/DCTDecode` Image XObjects (avoiding Android PdfDocument's
 * uncompressed/Flate bitmap bloat where a 2 MB photo expands to 12+ MB).
 */
object ImageToPdfConverter {

    const val MAX_IMAGES = 5
    const val A4_WIDTH_PT = 595.0
    const val A4_HEIGHT_PT = 842.0
    const val PAGE_MARGIN_PT = 16.0
    const val TARGET_MAX_PDF_BYTES = 9_200_000L // Comfortably below 10 MB (10,485,760 B) upload cap

    private data class CompressionProfile(val maxEdgePx: Int, val jpegQuality: Int)

    private val COMPRESSION_PROFILES = listOf(
        CompressionProfile(maxEdgePx = 2400, jpegQuality = 88),
        CompressionProfile(maxEdgePx = 2100, jpegQuality = 82),
        CompressionProfile(maxEdgePx = 1800, jpegQuality = 75),
        CompressionProfile(maxEdgePx = 1400, jpegQuality = 65)
    )

    fun calculateSampleSize(rawWidth: Int, rawHeight: Int, maxEdgePx: Int): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxEdgePx <= 0) return 1
        var sampleSize = 1
        val halfWidth = rawWidth / 2
        val halfHeight = rawHeight / 2
        // Use OR so BOTH dimensions are reduced when either edge is much larger than maxEdgePx
        while (halfWidth / sampleSize >= maxEdgePx || halfHeight / sampleSize >= maxEdgePx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun calculateA4Placement(
        imageWidth: Int,
        imageHeight: Int,
        pageWidth: Double = A4_WIDTH_PT,
        pageHeight: Double = A4_HEIGHT_PT,
        margin: Double = PAGE_MARGIN_PT
    ): PdfPlacement {
        val availWidth = (pageWidth - margin * 2.0).coerceAtLeast(1.0)
        val availHeight = (pageHeight - margin * 2.0).coerceAtLeast(1.0)
        val scale = min(availWidth / imageWidth.toDouble(), availHeight / imageHeight.toDouble())
        val drawWidth = imageWidth * scale
        val drawHeight = imageHeight * scale
        val left = (pageWidth - drawWidth) / 2.0
        val bottom = (pageHeight - drawHeight) / 2.0
        return PdfPlacement(left = left, bottom = bottom, width = drawWidth, height = drawHeight)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    /**
     * Converts selected image URIs into a compact multi-page PDF cached under
     * `cacheDir/shared_reports/`. Automatically adapts compression if the combined PDF
     * exceeds [TARGET_MAX_PDF_BYTES].
     */
    fun convertImagesToPdf(context: Context, imageUris: List<Uri>): GeneratedPdfResult {
        require(imageUris.isNotEmpty()) { "No images selected" }
        require(imageUris.size <= MAX_IMAGES) { "Maximum $MAX_IMAGES images allowed" }

        val sharedReportsDir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
        // Clean up older generated temp PDFs to prevent unbounded cache growth
        sharedReportsDir.listFiles { file ->
            file.isFile && file.name.startsWith("generated_report_") && file.name.endsWith(".pdf")
        }?.forEach { it.delete() }

        val outputFile = File(
            sharedReportsDir,
            "generated_report_${System.currentTimeMillis()}.pdf"
        )

        var lastPagesCount = 0
        for (profile in COMPRESSION_PROFILES) {
            val pages = imageUris.mapNotNull { uri ->
                decodeAndCompressToJpeg(context, uri, profile.maxEdgePx, profile.jpegQuality)
            }
            if (pages.isEmpty()) {
                throw IllegalStateException("Could not decode any selected images")
            }
            lastPagesCount = pages.size
            outputFile.outputStream().buffered().use { out ->
                writeJpegPagesToPdf(pages, out)
            }
            if (outputFile.length() <= TARGET_MAX_PDF_BYTES) {
                break
            }
        }

        return GeneratedPdfResult(
            file = outputFile,
            pageCount = lastPagesCount,
            sizeBytes = outputFile.length()
        )
    }

    private fun decodeAndCompressToJpeg(
        context: Context,
        uri: Uri,
        maxEdgePx: Int,
        jpegQuality: Int
    ): JpegPageData? {
        val resolver = context.contentResolver

        // 1. Read EXIF orientation (API 24+ supports ExifInterface(InputStream))
        val exifOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        // 2. Read raw dimensions without allocating pixels
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // 3. Subsample decode to stay memory-safe
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        // 4. Apply EXIF rotation if needed
        val oriented = applyExifOrientation(decoded, exifOrientation)
        if (oriented !== decoded) decoded.recycle()

        // 5. Exact resize so longest edge <= maxEdgePx
        val longest = maxOf(oriented.width, oriented.height)
        val scaled = if (longest > maxEdgePx) {
            val factor = maxEdgePx.toFloat() / longest.toFloat()
            val targetW = (oriented.width * factor).roundToInt().coerceAtLeast(1)
            val targetH = (oriented.height * factor).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                if (it !== oriented) oriented.recycle()
            }
        } else {
            oriented
        }

        // 6. Flatten onto a white canvas so transparent PNGs never turn black in JPEG
        val finalBitmap = if (scaled.hasAlpha()) {
            Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).also { flat ->
                val canvas = Canvas(flat)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(scaled, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                scaled.recycle()
            }
        } else {
            scaled
        }

        val width = finalBitmap.width
        val height = finalBitmap.height
        val baos = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
        finalBitmap.recycle()

        return JpegPageData(
            jpegBytes = baos.toByteArray(),
            width = width,
            height = height
        )
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Pure-Kotlin ISO 32000 / PDF 1.4 writer that embeds each [JpegPageData] directly
     * as a `/DCTDecode` image stream centered on an A4 page (`595 × 842 pt`).
     */
    fun writeJpegPagesToPdf(pages: List<JpegPageData>, out: OutputStream) {
        require(pages.isNotEmpty()) { "PDF must have at least one page" }

        var position = 0L
        fun writeAscii(text: String) {
            val bytes = text.toByteArray(Charsets.US_ASCII)
            out.write(bytes)
            position += bytes.size
        }
        fun writeRaw(bytes: ByteArray) {
            out.write(bytes)
            position += bytes.size
        }

        val totalObjects = 2 + pages.size * 3
        val offsets = LongArray(totalObjects + 1)

        // PDF 1.4 Header + binary marker comment
        writeAscii("%PDF-1.4\n")
        writeRaw(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        // Object 1: Catalog
        offsets[1] = position
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // Object 2: Pages tree
        offsets[2] = position
        val kids = (pages.indices).joinToString(" ") { i -> "${3 + i * 3} 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>\nendobj\n")

        // Page + Image XObject + Content stream triplets
        pages.forEachIndexed { index, page ->
            val pageObjId = 3 + index * 3
            val imgObjId = 4 + index * 3
            val contentObjId = 5 + index * 3

            val placement = calculateA4Placement(page.width, page.height)
            val contentStr = buildString {
                append("q\n")
                append("1 1 1 rg\n")
                append("0 0 595 842 re f\n")
                append(
                    String.format(
                        Locale.US,
                        "%.2f 0 0 %.2f %.2f %.2f cm\n",
                        placement.width,
                        placement.height,
                        placement.left,
                        placement.bottom
                    )
                )
                append("/Im0 Do\n")
                append("Q\n")
            }
            val contentBytes = contentStr.toByteArray(Charsets.US_ASCII)

            // Page object
            offsets[pageObjId] = position
            writeAscii(
                "$pageObjId 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                    "/Resources << /XObject << /Im0 $imgObjId 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\n" +
                    "endobj\n"
            )

            // Image XObject (/DCTDecode embeds raw JPEG directly with zero bloat)
            offsets[imgObjId] = position
            writeAscii(
                "$imgObjId 0 obj\n" +
                    "<< /Type /XObject /Subtype /Image " +
                    "/Width ${page.width} /Height ${page.height} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                    "/Filter /DCTDecode /Length ${page.jpegBytes.size} >>\n" +
                    "stream\n"
            )
            writeRaw(page.jpegBytes)
            writeAscii("\nendstream\nendobj\n")

            // Content stream
            offsets[contentObjId] = position
            writeAscii(
                "$contentObjId 0 obj\n" +
                    "<< /Length ${contentBytes.size} >>\n" +
                    "stream\n"
            )
            writeRaw(contentBytes)
            writeAscii("endstream\nendobj\n")
        }

        // Cross-reference table (each entry is strictly 20 bytes)
        val xrefOffset = position
        writeAscii("xref\n0 ${totalObjects + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (id in 1..totalObjects) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[id]))
        }

        // Trailer
        writeAscii(
            "trailer\n" +
                "<< /Size ${totalObjects + 1} /Root 1 0 R >>\n" +
                "startxref\n" +
                "$xrefOffset\n" +
                "%%EOF\n"
        )
        out.flush()
    }
}
