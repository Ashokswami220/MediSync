const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const {
  onDocumentCreated,
  onDocumentDeleted,
  onDocumentUpdated,
} = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const { logger } = require("firebase-functions");
const {
  extractCloudinaryAsset,
  destroyCloudinaryAsset,
} = require("./cloudinaryCleanup");

initializeApp();

const REGION = "asia-south1";
const REPORTS_CHANNEL_ID = "medisync_reports";

const cloudinaryCloudName = defineSecret("CLOUDINARY_CLOUD_NAME");
const cloudinaryApiKey = defineSecret("CLOUDINARY_API_KEY");
const cloudinaryApiSecret = defineSecret("CLOUDINARY_API_SECRET");

/**
 * Automatically sends an FCM push notification to the patient whenever
 * a new report document is created in `uploaded_documents/{docId}`.
 *
 * Colocated in `asia-south1` to match the Cloud Firestore database region.
 */
exports.notifyOnReportUploaded = onDocumentCreated(
  {
    document: "uploaded_documents/{docId}",
    region: REGION,
  },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      logger.warn("notifyOnReportUploaded triggered with empty snapshot");
      return;
    }

    const doc = snapshot.data();
    const docId = event.params.docId;
    const documentName = (doc.documentName || "Medical Report").trim();
    const linkedUserUid = (doc.linkedUserUid || "").trim();
    const linkedUserPhone = (doc.linkedUserPhone || "").trim();
    const linkedMember = (doc.linkedMember || "").trim();

    const candidateUserIds = [...new Set([linkedUserUid, linkedUserPhone].filter(Boolean))];
    if (candidateUserIds.length === 0) {
      logger.info("No linked user ID on uploaded document; skipping notification", { docId });
      return;
    }

    const db = getFirestore();
    let targetUserRef = null;
    let userData = null;

    for (const userId of candidateUserIds) {
      const ref = db.collection("users").doc(userId);
      const userSnap = await ref.get();
      if (userSnap.exists) {
        targetUserRef = ref;
        userData = userSnap.data();
        break;
      }
    }

    if (!userData || !targetUserRef) {
      logger.info("Target user profile not found; skipping notification", {
        docId,
        candidateUserIds,
      });
      return;
    }

    const fcmToken = (userData.fcmToken || "").trim();
    if (!fcmToken) {
      logger.info("Target user has no registered FCM token yet; skipping notification", {
        docId,
        userId: targetUserRef.id,
      });
      return;
    }

    const body = linkedMember
      ? `A new report '${documentName}' has been uploaded for ${linkedMember}.`
      : `A new report '${documentName}' has been uploaded for you.`;

    const message = {
      token: fcmToken,
      notification: {
        title: "New Report Uploaded",
        body,
      },
      data: {
        type: "REPORT_UPLOADED",
        documentId: docId,
        documentName,
        linkedMember,
        fileUrl: String(doc.fileUrl || ""),
      },
      android: {
        priority: "high",
        notification: {
          channelId: REPORTS_CHANNEL_ID,
          icon: "ic_notification",
          color: "#007980",
          sound: "default",
        },
      },
    };

    try {
      const messageId = await getMessaging().send(message);
      logger.info("Report push notification sent", {
        docId,
        userId: targetUserRef.id,
        messageId,
      });
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      logger.error("Failed to send report push notification", {
        docId,
        userId: targetUserRef.id,
        code,
        error: error.message,
      });

      // Clean up expired/uninstalled FCM tokens automatically
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
      ) {
        await targetUserRef.update({ fcmToken: "" });
        logger.info("Cleared stale FCM token on user profile", {
          userId: targetUserRef.id,
        });
      }
    }
  }
);

/**
 * When an admin approves an ACCOUNT deletion request in `deletion_requests/{requestId}`,
 * automatically deletes the user's Firebase Auth account so deletion is complete end-to-end.
 */
exports.onDeletionRequestApproved = onDocumentUpdated(
  {
    document: "deletion_requests/{requestId}",
    region: REGION,
  },
  async (event) => {
    const before = event.data && event.data.before ? event.data.before.data() : null;
    const after = event.data && event.data.after ? event.data.after.data() : null;
    if (!before || !after) return;

    // Only run on transition into APPROVED for ACCOUNT deletion requests
    if (before.status === "APPROVED" || after.status !== "APPROVED") return;
    if (after.type !== "ACCOUNT") return;

    const requestId = event.params.requestId;
    const auth = getAuth();
    const authUid = (after.authUid || "").trim();
    const phone = (after.userPhone || after.userUid || "").trim();

    try {
      if (authUid) {
        await auth.deleteUser(authUid);
        logger.info("Deleted Firebase Auth user via authUid", { requestId, authUid });
        return;
      }

      if (phone) {
        const userRecord = await auth.getUserByPhoneNumber(phone);
        await auth.deleteUser(userRecord.uid);
        logger.info("Deleted Firebase Auth user via phone lookup", {
          requestId,
          uid: userRecord.uid,
          phone,
        });
      }
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      if (code === "auth/user-not-found") {
        logger.info("Firebase Auth user already deleted or never signed in", {
          requestId,
          authUid,
          phone,
        });
        return;
      }
      logger.error("Failed to delete Firebase Auth user on approved account request", {
        requestId,
        code,
        error: error.message,
      });
    }
  }
);

/**
 * Automatically deletes the backing PDF/image from Cloudinary whenever a report
 * document is deleted from `uploaded_documents/{docId}` (single delete, clear user data,
 * approved deletion requests, or manual Firestore Console cleanup).
 *
 * Keeps `CLOUDINARY_API_SECRET` strictly server-side in Google Cloud Secret Manager
 * instead of shipping it inside the Android APK.
 */
exports.cleanupCloudinaryOnReportDeleted = onDocumentDeleted(
  {
    document: "uploaded_documents/{docId}",
    region: REGION,
    secrets: [cloudinaryCloudName, cloudinaryApiKey, cloudinaryApiSecret],
  },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      logger.warn("cleanupCloudinaryOnReportDeleted triggered with empty snapshot");
      return;
    }

    const docId = event.params.docId;
    const doc = snapshot.data();
    const { publicId, resourceType } = extractCloudinaryAsset(doc);

    if (!publicId) {
      logger.info("Deleted document has no Cloudinary publicId/fileUrl; skipping cleanup", {
        docId,
      });
      return;
    }

    const cloudName = cloudinaryCloudName.value().trim();
    const apiKey = cloudinaryApiKey.value().trim();
    const apiSecret = cloudinaryApiSecret.value().trim();

    if (!cloudName || !apiKey || !apiSecret) {
      logger.error("Cloudinary secrets are not configured; cannot destroy deleted asset", {
        docId,
        publicId,
      });
      return;
    }

    try {
      const result = await destroyCloudinaryAsset({
        cloudName,
        apiKey,
        apiSecret,
        publicId,
        resourceType,
      });
      if (result.ok) {
        logger.info("Cloudinary asset cleanup completed", {
          docId,
          publicId,
          resourceType: result.type,
          result: result.json.result || "unknown",
        });
      } else {
        logger.error("Cloudinary destroy returned error status", {
          docId,
          publicId,
          resourceType: result.type,
          status: result.status,
          error: result.json && result.json.error ? result.json.error.message : "unknown",
        });
      }
    } catch (error) {
      logger.error("Failed to destroy Cloudinary asset for deleted report", {
        docId,
        publicId,
        resourceType,
        error: error.message,
      });
    }
  }
);
