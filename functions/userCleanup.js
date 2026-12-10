/**
 * Server-side user deletion helpers:
 *  - Paginated deletion of `users/{userId}/khata_entries` subcollection docs
 *  - Cleanup of any remaining `uploaded_documents` linked to the deleted user
 *  - Deletion of the corresponding Firebase Authentication user (by `authUid` or E.164 phone)
 */

async function deleteCollectionInBatches(db, collectionRef, batchSize = 400) {
  let deletedCount = 0;
  while (true) {
    const snap = await collectionRef.limit(batchSize).get();
    if (!snap || snap.empty) break;

    const batch = db.batch();
    snap.docs.forEach((doc) => batch.delete(doc.ref));
    await batch.commit();
    deletedCount += snap.docs.length;

    if (snap.docs.length < batchSize) break;
  }
  return deletedCount;
}

async function deleteLinkedDocuments(db, userId, phone, batchSize = 400) {
  const refsById = new Map();
  const docsCollection = db.collection("uploaded_documents");

  if (userId) {
    const byUid = await docsCollection.where("linkedUserUid", "==", userId).get();
    if (byUid && !byUid.empty) {
      byUid.docs.forEach((doc) => refsById.set(doc.id, doc.ref));
    }
  }

  if (phone) {
    const byPhone = await docsCollection.where("linkedUserPhone", "==", phone).get();
    if (byPhone && !byPhone.empty) {
      byPhone.docs.forEach((doc) => refsById.set(doc.id, doc.ref));
    }
  }

  const refs = Array.from(refsById.values());
  for (let i = 0; i < refs.length; i += batchSize) {
    const chunk = refs.slice(i, i + batchSize);
    const batch = db.batch();
    chunk.forEach((ref) => batch.delete(ref));
    await batch.commit();
  }
  return refs.length;
}

async function deleteFirebaseAuthUser({ auth, authUid, phone, logger, meta = {} }) {
  const cleanAuthUid = String(authUid || "").trim();
  const cleanPhone = String(phone || "").trim();

  if (cleanAuthUid) {
    try {
      await auth.deleteUser(cleanAuthUid);
      logger.info("Deleted Firebase Auth user via authUid", { ...meta, authUid: cleanAuthUid });
      return { deleted: true, method: "authUid", uid: cleanAuthUid };
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      if (code !== "auth/user-not-found") {
        throw error;
      }
      // Fall through to phone lookup in case authUid was stale
    }
  }

  if (cleanPhone && cleanPhone.startsWith("+")) {
    try {
      const userRecord = await auth.getUserByPhoneNumber(cleanPhone);
      await auth.deleteUser(userRecord.uid);
      logger.info("Deleted Firebase Auth user via phone lookup", {
        ...meta,
        uid: userRecord.uid,
        phone: cleanPhone,
      });
      return { deleted: true, method: "phone", uid: userRecord.uid };
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      if (code === "auth/user-not-found") {
        logger.info("Firebase Auth user already deleted or never signed in", {
          ...meta,
          authUid: cleanAuthUid,
          phone: cleanPhone,
        });
        return { deleted: false, reason: "not-found" };
      }
      throw error;
    }
  }

  logger.info("No authUid or E.164 phone available for Firebase Auth deletion", {
    ...meta,
    authUid: cleanAuthUid,
    phone: cleanPhone,
  });
  return { deleted: false, reason: "no-identifier" };
}

module.exports = {
  deleteCollectionInBatches,
  deleteLinkedDocuments,
  deleteFirebaseAuthUser,
};
