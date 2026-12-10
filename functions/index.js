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
const {
  deleteCollectionInBatches,
  deleteLinkedDocuments,
  deleteFirebaseAuthUser,
} = require("./userCleanup");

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

    // Never send patient report upload alerts to an ADMIN account
    if (String(userData.role || "").toUpperCase() === "ADMIN") {
      logger.info("Target account is ADMIN; skipping patient report notification", {
        docId,
        userId: targetUserRef.id,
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

    // Skip if the uploading Admin shares the exact same device FCM token (e.g., same phone testing)
    const uploaderPhone = String(doc.uploaderPhone || "").trim();
    if (uploaderPhone) {
      if (uploaderPhone === targetUserRef.id) {
        logger.info("Uploader matches target user; skipping self notification", { docId });
        return;
      }
      try {
        const uploaderSnap = await db.collection("users").doc(uploaderPhone).get();
        const uploaderToken = uploaderSnap.exists
          ? String((uploaderSnap.data() || {}).fcmToken || "").trim()
          : "";
        if (uploaderToken && uploaderToken === fcmToken) {
          logger.info("Target user shares uploader device FCM token; skipping duplicate alert on admin device", {
            docId,
            targetUserId: targetUserRef.id,
            uploaderPhone,
          });
          return;
        }
      } catch (err) {
        logger.warn("Could not check uploader FCM token; continuing notification", {
          docId,
          error: err.message,
        });
      }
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
        targetUserUid: targetUserRef.id,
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
      await deleteFirebaseAuthUser({
        auth,
        authUid,
        phone,
        logger,
        meta: { requestId },
      });
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      logger.error("Failed to delete Firebase Auth user on approved account request", {
        requestId,
        code,
        error: error.message,
      });
    }
  }
);

/**
 * Whenever an admin deletes a user profile in `users/{userId}` (from Users List,
 * User Detail, approved account deletion, or Firebase Console), automatically:
 *  1. Deletes all subcollection docs under `users/{userId}/khata_entries` (no orphans)
 *  2. Deletes any remaining `uploaded_documents` linked to the user (triggers Cloudinary cleanup)
 *  3. Deletes the user's Firebase Authentication account so they cannot sign back in with old session
 */
exports.cleanupOnUserDeleted = onDocumentDeleted(
  {
    document: "users/{userId}",
    region: REGION,
  },
  async (event) => {
    const userId = event.params.userId;
    const deletedUser = event.data ? event.data.data() : {};
    const db = getFirestore();
    const auth = getAuth();

    const authUid = String((deletedUser && deletedUser.authUid) || "").trim();
    const phone = String(
      (deletedUser && deletedUser.phoneNumber) || (userId.startsWith("+") ? userId : "")
    ).trim();

    // 1. Delete any remaining khata_entries subcollection documents
    try {
      const khataRef = db.collection("users").doc(userId).collection("khata_entries");
      const deletedEntries = await deleteCollectionInBatches(db, khataRef);
      if (deletedEntries > 0) {
        logger.info("Deleted orphaned khata_entries subcollection docs", {
          userId,
          deletedEntries,
        });
      }
    } catch (error) {
      logger.error("Failed to clean up khata_entries on user deletion", {
        userId,
        error: error.message,
      });
    }

    // 2. Delete any remaining linked uploaded_documents (triggers Cloudinary cleanup)
    try {
      const deletedDocs = await deleteLinkedDocuments(db, userId, phone);
      if (deletedDocs > 0) {
        logger.info("Deleted remaining uploaded_documents for deleted user", {
          userId,
          deletedDocs,
        });
      }
    } catch (error) {
      logger.error("Failed to clean up uploaded_documents on user deletion", {
        userId,
        error: error.message,
      });
    }

    // 3. Delete Firebase Authentication account
    try {
      await deleteFirebaseAuthUser({
        auth,
        authUid,
        phone,
        logger,
        meta: { userId },
      });
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      logger.error("Failed to delete Firebase Auth user on admin user deletion", {
        userId,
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
