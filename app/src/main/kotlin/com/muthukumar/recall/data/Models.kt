package com.muthukumar.recall.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

enum class SourceKind(val label: String) {
    VIDEO("Video"), ARTICLE("Article"), POST("Post"), PODCAST("Podcast"), BOOK("Book"), NOTE("Note"), OTHER("Other");

    companion object {
        fun parse(s: String?): SourceKind? = s?.trim()?.uppercase()?.let { v ->
            entries.firstOrNull { it.name == v } ?: when (v) {
                "YOUTUBE", "LECTURE", "TALK", "COURSE" -> VIDEO
                "BLOG", "BLOG POST", "PAGE", "WEBSITE", "PAPER", "DOC", "DOCS" -> ARTICLE
                "TWEET", "THREAD", "COMMENT", "REDDIT", "X" -> POST
                "AUDIO", "EPISODE" -> PODCAST
                else -> null
            }
        }

        /** Best guess from the link itself, used when the AI didn't say. */
        fun guess(url: String): SourceKind {
            val u = url.lowercase()
            return when {
                u.isBlank() -> OTHER
                listOf("youtube.com", "youtu.be", "vimeo.com", "loom.com", "ted.com").any { it in u } -> VIDEO
                listOf("twitter.com", "x.com/", "reddit.com", "news.ycombinator.com", "linkedin.com", "threads.net", "bsky.app", "mastodon").any { it in u } -> POST
                listOf("spotify.com/episode", "podcasts.apple.com", "overcast.fm", "pca.st").any { it in u } -> PODCAST
                else -> ARTICLE
            }
        }
    }
}

/** Where a card's knowledge came from: anything from a video to a Reddit comment. */
data class Source(
    val kind: SourceKind = SourceKind.OTHER,
    val title: String = "",
    val url: String = "",
    val author: String = "",
) {
    val isEmpty get() = title.isBlank() && url.isBlank() && author.isBlank()

    fun toJson(): JSONObject = JSONObject().put("kind", kind.name.lowercase()).put("title", title).put("url", url).put("author", author)

    companion object {
        fun fromJson(o: JSONObject?): Source? {
            if (o == null) return null
            val url = o.optString("url").trim()
            val s = Source(
                kind = SourceKind.parse(o.optString("kind").ifBlank { o.optString("type") }) ?: SourceKind.guess(url),
                title = o.optString("title").ifBlank { o.optString("name") }.trim(),
                url = url,
                author = o.optString("author").ifBlank { o.optString("channel") }.ifBlank { o.optString("by") }.trim(),
            )
            return s.takeUnless { it.isEmpty }
        }
    }
}

@Entity(tableName = "decks")
@TypeConverters(FlashConverters::class)
data class Deck(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val source: Source? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("title", title).put("description", description).put("tags", JSONArray(tags))
        .put("source", source?.toJson() ?: JSONObject.NULL).put("createdAt", createdAt)

    companion object {
        fun fromJson(id: String, o: JSONObject, updatedAt: Long) = Deck(
            id = id,
            title = o.optString("title"),
            description = o.optString("description"),
            tags = o.optJSONArray("tags").strings(),
            source = Source.fromJson(o.optJSONObject("source")),
            createdAt = o.optLong("createdAt", updatedAt),
            updatedAt = updatedAt,
            dirty = false,
        )
    }
}

/** A question/answer card plus its spaced-repetition state. */
@Entity(tableName = "cards")
@TypeConverters(FlashConverters::class)
data class Card(
    @PrimaryKey val id: String,
    val deckId: String,
    val question: String,
    val answer: String,
    /** The "why": context or an example shown under the answer. */
    val explanation: String = "",
    val tags: List<String> = emptyList(),
    /** "m:ss" or "h:mm:ss" into a video or podcast; empty otherwise. */
    val timestamp: String = "",
    /** Overrides the deck's source when set. */
    val source: Source? = null,
    /** A longer Markdown write-up pasted from an AI ("Go deeper"); empty when there's none. */
    val deepDive: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // Spaced repetition (see Srs)
    val ease: Double = Srs.START_EASE,
    val intervalDays: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    /** 0 = never studied (a new card). */
    val dueAt: Long = 0,
    val lastReviewedAt: Long = 0,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
) {
    val isNew get() = lastReviewedAt == 0L

    fun toJson(): JSONObject = JSONObject()
        .put("deckId", deckId).put("question", question).put("answer", answer).put("explanation", explanation)
        .put("tags", JSONArray(tags)).put("timestamp", timestamp).put("source", source?.toJson() ?: JSONObject.NULL)
        .put("createdAt", createdAt).put("ease", ease).put("intervalDays", intervalDays).put("reps", reps)
        .put("lapses", lapses).put("dueAt", dueAt).put("lastReviewedAt", lastReviewedAt).put("deepDive", deepDive)

    companion object {
        fun fromJson(id: String, o: JSONObject, updatedAt: Long) = Card(
            id = id,
            deckId = o.optString("deckId"),
            question = o.optString("question"),
            answer = o.optString("answer"),
            explanation = o.optString("explanation"),
            tags = o.optJSONArray("tags").strings(),
            timestamp = o.optString("timestamp"),
            source = Source.fromJson(o.optJSONObject("source")),
            deepDive = o.optString("deepDive"),
            createdAt = o.optLong("createdAt", updatedAt),
            updatedAt = updatedAt,
            ease = o.optDouble("ease", Srs.START_EASE),
            intervalDays = o.optDouble("intervalDays", 0.0),
            reps = o.optInt("reps"),
            lapses = o.optInt("lapses"),
            dueAt = o.optLong("dueAt"),
            lastReviewedAt = o.optLong("lastReviewedAt"),
            dirty = false,
        )
    }
}

/** Reviews done on one day ("2026-10-20"): drives the streak and the daily new-card limit. */
@Entity(tableName = "days")
data class DayLog(
    @PrimaryKey val day: String,
    val reviews: Int = 0,
    val newCards: Int = 0,
    val again: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val dirty: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().put("reviews", reviews).put("newCards", newCards).put("again", again)

    companion object {
        fun fromJson(day: String, o: JSONObject, updatedAt: Long) =
            DayLog(day, o.optInt("reviews"), o.optInt("newCards"), o.optInt("again"), updatedAt, dirty = false)
    }
}

fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).trim().takeIf(String::isNotEmpty) }

class FlashConverters {
    @TypeConverter fun listToString(v: List<String>): String = JSONArray(v).toString()
    @TypeConverter fun stringToList(v: String): List<String> = runCatching { JSONArray(v).strings() }.getOrDefault(emptyList())
    @TypeConverter fun sourceToString(s: Source?): String? = s?.toJson()?.toString()
    @TypeConverter fun stringToSource(v: String?): Source? = v?.let { runCatching { Source.fromJson(JSONObject(it)) }.getOrNull() }
}

@Dao
interface FlashDao {
    @Query("SELECT * FROM decks WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeDecks(): Flow<List<Deck>>

    @Query("SELECT * FROM cards WHERE deleted = 0")
    fun observeCards(): Flow<List<Card>>

    @Query("SELECT * FROM days ORDER BY day DESC LIMIT 400")
    fun observeDays(): Flow<List<DayLog>>

    @Query("SELECT * FROM decks WHERE id = :id") suspend fun deck(id: String): Deck?
    @Query("SELECT * FROM cards WHERE id = :id") suspend fun card(id: String): Card?
    @Query("SELECT * FROM cards WHERE deckId = :deckId AND deleted = 0") suspend fun cardsOf(deckId: String): List<Card>
    @Query("SELECT * FROM cards WHERE deleted = 0") suspend fun allCards(): List<Card>
    @Query("SELECT * FROM days WHERE day = :day") suspend fun day(day: String): DayLog?
    @Query("SELECT COUNT(*) FROM decks") suspend fun deckCount(): Int

    @Upsert suspend fun upsertDeck(d: Deck)
    @Upsert suspend fun upsertCards(c: List<Card>)
    @Upsert suspend fun upsertCard(c: Card)
    @Upsert suspend fun upsertDay(d: DayLog)

    @Query("SELECT * FROM decks WHERE dirty = 1") suspend fun dirtyDecks(): List<Deck>
    @Query("SELECT * FROM cards WHERE dirty = 1") suspend fun dirtyCards(): List<Card>
    @Query("SELECT * FROM days WHERE dirty = 1") suspend fun dirtyDays(): List<DayLog>

    @Query("UPDATE decks SET dirty = 0 WHERE id = :id AND updatedAt = :at") suspend fun cleanDeck(id: String, at: Long)
    @Query("UPDATE cards SET dirty = 0 WHERE id = :id AND updatedAt = :at") suspend fun cleanCard(id: String, at: Long)
    @Query("UPDATE days SET dirty = 0 WHERE day = :day AND updatedAt = :at") suspend fun cleanDay(day: String, at: Long)

    @Query("DELETE FROM decks WHERE deleted = 1 AND dirty = 0") suspend fun purgeDecks()
    @Query("DELETE FROM cards WHERE deleted = 1 AND dirty = 0") suspend fun purgeCards()

    @Query("DELETE FROM decks") suspend fun clearDecks()
    @Query("DELETE FROM cards") suspend fun clearCards()
    @Query("DELETE FROM days") suspend fun clearDays()
}

@Database(entities = [Deck::class, Card::class, DayLog::class], version = 2, exportSchema = false)
abstract class FlashDatabase : RoomDatabase() {
    abstract fun dao(): FlashDao

    companion object {
        /** v2: cards.deepDive. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN deepDive TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
