package com.muthukumar.recall.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestoreSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Cloud Firestore sync via the Firebase Android SDK, scoped per signed-in user under
 * `users/{uid}/{collection}`. Room is Recall's offline cache, so this store uses an
 * in-memory Firestore cache and talks directly to the server during sync.
 */
class FirestoreStore(private val auth: AuthRepository) : DocumentStore {
    override val label: String
        get() = auth.projectId.takeIf { it.isNotBlank() }?.let { "Firebase · $it" } ?: "Firebase"

    private fun col(collection: String) =
        db.collection("users").document(auth.currentUid ?: error("Not signed in")).collection(collection)

    override suspend fun changesSince(collection: String, since: Long): List<RemoteDoc> = withContext(Dispatchers.IO) {
        withTimeout(15_000) {
            val snap = col(collection)
                .whereGreaterThan("updatedAt", since)
                .get(Source.SERVER)
                .await()
            snap.documents.map { d ->
                val raw = d.getString("data")
                val data = raw?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
                RemoteDoc(
                    id = d.id,
                    data = data,
                    updatedAt = d.getLong("updatedAt") ?: 0L,
                    deleted = d.getBoolean("deleted") ?: false,
                )
            }
        }
    }

    override suspend fun put(collection: String, doc: RemoteDoc) = withContext(Dispatchers.IO) {
        withTimeout(15_000) {
            col(collection).document(doc.id).set(
                mapOf(
                    "data" to doc.data.toString(),
                    "updatedAt" to doc.updatedAt,
                    "deleted" to doc.deleted,
                ),
            ).await()
            Unit
        }
    }

    override suspend fun delete(collection: String, id: String, updatedAt: Long) =
        put(collection, RemoteDoc(id, JSONObject(), updatedAt, deleted = true))

    override suspend fun ping(): String? = withContext(Dispatchers.IO) {
        try {
            withTimeout(10_000) {
                col(FlashRepository.DECKS).limit(1).get(Source.SERVER).await()
            }
            null
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
    }

    companion object {
        private val db: FirebaseFirestore by lazy {
            FirebaseFirestore.getInstance().apply {
                runCatching {
                    firestoreSettings = firestoreSettings {
                        setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    }
                }
            }
        }
    }
}
