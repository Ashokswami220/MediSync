const crypto = require("crypto");

/**
 * Extracts `{ publicId, resourceType }` from an `uploaded_documents` Firestore record,
 * falling back to parsing `fileUrl` for legacy documents that omitted `publicId`.
 */
function extractCloudinaryAsset(doc) {
  if (!doc || typeof doc !== "object") {
    return { publicId: "", resourceType: "image" };
  }

  let publicId = String(doc.publicId || "").trim();
  let resourceType = String(doc.resourceType || "").trim() || "image";

  if (!publicId) {
    const fileUrl = String(doc.fileUrl || "").trim();
    if (fileUrl) {
      resourceType = fileUrl.includes("/raw/") ? "raw" : "image";
      const cleanUrl = fileUrl.split("?")[0];
      const uploadIdx = cleanUrl.indexOf("/upload/");
      if (uploadIdx !== -1) {
        let afterUpload = cleanUrl.slice(uploadIdx + "/upload/".length);
        // Strip optional Cloudinary version prefix like "v1733684710/"
        afterUpload = afterUpload.replace(/^v\d+\//, "");
        try {
          afterUpload = decodeURIComponent(afterUpload);
        } catch (_) {
          // Keep raw segment if malformed percent-encoding
        }
        if (resourceType === "image") {
          const lastDot = afterUpload.lastIndexOf(".");
          publicId = lastDot !== -1 ? afterUpload.slice(0, lastDot) : afterUpload;
        } else {
          publicId = afterUpload;
        }
      }
    }
  }

  return { publicId, resourceType };
}

/**
 * Computes the Cloudinary REST API SHA-1 signature for `/destroy`.
 * Parameters are sorted alphabetically (`invalidate`, `public_id`, `timestamp`)
 * with `apiSecret` appended directly.
 */
function buildCloudinaryDestroySignature({
  publicId,
  timestamp,
  invalidate = true,
  apiSecret,
}) {
  const params = [];
  if (invalidate) {
    params.push("invalidate=true");
  }
  params.push(`public_id=${publicId}`);
  params.push(`timestamp=${timestamp}`);
  const payload = `${params.join("&")}${apiSecret}`;
  return crypto.createHash("sha1").update(payload).digest("hex");
}

async function destroyCloudinaryAsset({
  cloudName,
  apiKey,
  apiSecret,
  publicId,
  resourceType,
  fetchImpl = fetch,
}) {
  const callDestroy = async (type) => {
    const timestamp = Math.floor(Date.now() / 1000);
    const signature = buildCloudinaryDestroySignature({
      publicId,
      timestamp,
      invalidate: true,
      apiSecret,
    });

    const body = new URLSearchParams({
      public_id: publicId,
      timestamp: String(timestamp),
      invalidate: "true",
      api_key: apiKey,
      signature,
    });

    const url = `https://api.cloudinary.com/v1_1/${encodeURIComponent(cloudName)}/${encodeURIComponent(type)}/destroy`;
    const response = await fetchImpl(url, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString(),
    });
    const json = await response.json().catch(() => ({}));
    return { status: response.status, ok: response.ok, type, json };
  };

  let res = await callDestroy(resourceType);
  if (res.json && res.json.result === "not found") {
    const fallbackType = resourceType === "raw" ? "image" : "raw";
    const retryRes = await callDestroy(fallbackType);
    if (retryRes.ok && retryRes.json && retryRes.json.result === "ok") {
      res = retryRes;
    }
  }
  return res;
}

module.exports = {
  extractCloudinaryAsset,
  buildCloudinaryDestroySignature,
  destroyCloudinaryAsset,
};
