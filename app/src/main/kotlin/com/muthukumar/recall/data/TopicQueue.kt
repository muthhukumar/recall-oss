package com.muthukumar.recall.data

import android.content.Context
import org.json.JSONObject
import java.util.UUID

/** A topic waiting for a worker to turn it into cards. */
data class ScheduledTopic(
    val id: String,
    val topic: String,
    val focus: String = "",
    val status: String = QUEUED,
    val error: String = "",
    val createdAt: Long = 0,
    val startedAt: Long = 0,
) {
    val working get() = status == WORKING
    val failed get() = status == FAILED

    fun toJson(): JSONObject = JSONObject()
        .put("topic", topic).put("focus", focus).put("status", status).put("error", error)
        .put("createdAt", createdAt).put("startedAt", startedAt)

    companion object {
        const val QUEUED = "queued"
        const val WORKING = "working"
        const val FAILED = "failed"

        fun fromDoc(d: RemoteDoc) = ScheduledTopic(
            id = d.id,
            topic = d.data.optString("topic"),
            focus = d.data.optString("focus"),
            status = d.data.optString("status").ifBlank { QUEUED },
            error = d.data.optString("error"),
            createdAt = d.data.optLong("createdAt"),
            startedAt = d.data.optLong("startedAt"),
        )
    }
}

/**
 * Scheduled topics live in Firestore (`users/{uid}/flashcards_topics`).
 * Kept ready for future wiring while ScheduleScreen entry points remain hidden.
 */
class TopicQueue(private val context: Context) {
    private val store by lazy { FirestoreStore(AuthRepository.get(context)) }

    /** The queue, oldest first. Throws when offline. */
    suspend fun list(): List<ScheduledTopic> =
        store.changesSince(TOPICS, 0).filter { !it.deleted }.map(ScheduledTopic::fromDoc).sortedBy { it.createdAt }

    suspend fun add(topic: String, focus: String): ScheduledTopic {
        val now = System.currentTimeMillis()
        val t = ScheduledTopic(
            id = "st-" + UUID.randomUUID().toString().replace("-", "").take(16),
            topic = topic.trim().replace(Regex("\\s+"), " "), focus = focus.trim(), createdAt = now,
        )
        store.put(TOPICS, RemoteDoc(t.id, t.toJson(), now))
        return t
    }

    suspend fun remove(t: ScheduledTopic) = store.delete(TOPICS, t.id, System.currentTimeMillis())

    suspend fun retry(t: ScheduledTopic) {
        val next = t.copy(status = ScheduledTopic.QUEUED, error = "", startedAt = 0)
        store.put(TOPICS, RemoteDoc(t.id, next.toJson(), System.currentTimeMillis()))
    }

    companion object {
        const val TOPICS = "flashcards_topics"
    }
}
