package com.example.medisync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Sharp-cornered (0dp radius) document container with a crisp folded top-left paper corner.
 */
@Composable
fun FoldedDocContainer(
    modifier: Modifier = Modifier,
    foldSize: Dp = 20.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    foldFillColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val foldPx = with(density) { foldSize.toPx() }
    val foldedDocShape = remember(foldPx) {
        GenericShape { size, _ ->
            val fold = foldPx.coerceAtMost(minOf(size.width, size.height) / 3f)
            moveTo(fold, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            lineTo(0f, fold)
            close()
        }
    }

    Box(
        modifier = modifier
            .clip(foldedDocShape)
            .background(backgroundColor)
            .drawWithContent {
                drawContent()

                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val fold = foldPx.coerceAtMost(minOf(size.width, size.height) / 3f)

                // Folded top-left document flap
                val flapPath = Path().apply {
                    moveTo(fold, half)
                    lineTo(fold, fold)
                    lineTo(half, fold)
                    close()
                }
                drawPath(path = flapPath, color = foldFillColor)

                // Inner crease border of the folded corner
                val creasePath = Path().apply {
                    moveTo(fold, half)
                    lineTo(fold, fold)
                    lineTo(half, fold)
                }
                drawPath(
                    path = creasePath,
                    color = borderColor,
                    style = Stroke(width = strokePx)
                )

                // Crisp 1dp outer document outline including the folded diagonal
                val outlinePath = Path().apply {
                    moveTo(fold, half)
                    lineTo(size.width - half, half)
                    lineTo(size.width - half, size.height - half)
                    lineTo(half, size.height - half)
                    lineTo(half, fold)
                    close()
                }
                drawPath(
                    path = outlinePath,
                    color = borderColor,
                    style = Stroke(width = strokePx)
                )
            },
        content = content
    )
}
