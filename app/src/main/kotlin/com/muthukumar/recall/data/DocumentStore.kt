package com.muthukumar.recall.data

import org.json.JSONObject

/** One JSON document in a remote collection. */
data class RemoteDoc(
    val id: String,
    val data: JSONObject,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

/**
 * Storage contract for syncing decks, cards, and daily logs.
 *
 * Documents are last-write-wins on [RemoteDoc.updatedAt]; deletions are tombstones
 * so other devices learn about them.
 */
interface DocumentStore {
    val label: String

    /** Documents (including tombstones) changed after [since] (epoch ms). */
    suspend fun changesSince(collection: String, since: Long): List<RemoteDoc>

    /** Creates or replaces a document. */
    suspend fun put(collection: String, doc: RemoteDoc)

    /** Records a deletion tombstone. */
    suspend fun delete(collection: String, id: String, updatedAt: Long)

    /** Null when reachable, otherwise an error message. */
    suspend fun ping(): String?
}
