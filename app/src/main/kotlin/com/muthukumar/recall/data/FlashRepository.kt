package com.muthukumar.recall.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Flash cards live in a local Room database (works offline) and sync per user to
 * Cloud Firestore under `users/{uid}/flashcards_*`.
 */
class FlashRepository private constructor(private val context: Context) {
    private val db = Room.databaseBuilder(context, FlashDatabase::class.java, "flashcards.db")
        .addMigrations(FlashDatabase.MIGRATION_1_2).build()
    private val dao = db.dao()
    private val prefs = context.getSharedPreferences("flashcards", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val auth by lazy { AuthRepository.get(context) }
    private val store: DocumentStore by lazy { FirestoreStore(auth) }

    val decks: Flow<List<Deck>> = dao.observeDecks()
    val cards: Flow<List<Card>> = dao.observeCards()
    val days: Flow<List<DayLog>> = dao.observeDays()

    // ---------- settings ----------

    var newPerDay: Int
        get() = prefs.getInt("new_per_day", 20)
        set(v) = prefs.edit().putInt("new_per_day", v).apply()

    var reminderOn: Boolean
        get() = prefs.getBoolean("reminder_on", false)
        set(v) = prefs.edit().putBoolean("reminder_on", v).apply()

    /** Minutes after midnight. */
    var reminderAt: Int
        get() = prefs.getInt("reminder_at", 20 * 60)
        set(v) = prefs.edit().putInt("reminder_at", v).apply()

    // ---------- account & seeding ----------

    /** Ensures local Room state matches [uid], clearing another user's cached rows if needed. */
    suspend fun prepareForUser(uid: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            val prevUid = prefs.getString("last_uid", null)
            if (prevUid != null && prevUid != uid) {
                db.withTransaction {
                    dao.clearDecks()
                    dao.clearCards()
                    dao.clearDays()
                }
                prefs.edit().remove("seeded").apply()
            }
            prefs.edit().putString("last_uid", uid).apply()
            seedIfEmptyLocked()
        }
    }

    // ---------- import ----------

    suspend fun plan(draft: DeckDraft, title: String): ImportPlan = withContext(Dispatchers.IO) {
        val id = CardFormat.deckIdOf(draft, title)
        val existing = dao.deck(id)
        CardFormat.planImport(draft, title, existing, dao.cardsOf(id).associateBy { it.id })
    }

    suspend fun apply(plans: List<ImportPlan>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            for (p in plans) {
                dao.upsertDeck(p.deck.copy(updatedAt = now, dirty = true))
                dao.upsertCards(p.changes.map { it.copy(updatedAt = now, dirty = true) })
            }
        }
    }

    /**
     * Starter decks, once, on a brand-new install (deterministic ids, so other devices merge).
     * They're written as already synced and as old as possible: a first sync then never pushes
     * them, and any copy already in the cloud, with your review progress, replaces them.
     */
    suspend fun seedIfEmpty() = lock.withLock {
        withContext(Dispatchers.IO) { seedIfEmptyLocked() }
    }

    private suspend fun seedIfEmptyLocked() {
        if (prefs.getBoolean("seeded", false)) return
        if (dao.deckCount() == 0) {
            val files = context.assets.list("seed").orEmpty().sorted()
            val now = System.currentTimeMillis()
            val plans = files.flatMap { f ->
                val text = context.assets.open("seed/$f").bufferedReader().use { it.readText() }
                (CardFormat.parse(text) as? ParseResult.Ok)?.decks.orEmpty().map { plan(it, it.title) }
            }.mapIndexed { i, p -> p.copy(deck = p.deck.copy(createdAt = now - i * 1000L)) }
            db.withTransaction {
                for (p in plans) {
                    dao.upsertDeck(p.deck.copy(updatedAt = SEED_UPDATED_AT, dirty = false))
                    dao.upsertCards(p.changes.map { it.copy(updatedAt = SEED_UPDATED_AT, dirty = false) })
                }
            }
        }
        prefs.edit().putBoolean("seeded", true).apply()
    }

    // ---------- editing ----------

    suspend fun saveDeck(d: Deck) = dao.upsertDeck(d.copy(updatedAt = System.currentTimeMillis(), dirty = true))

    suspend fun saveCard(c: Card) = dao.upsertCard(c.copy(updatedAt = System.currentTimeMillis(), dirty = true))

    suspend fun deleteCard(id: String) {
        val c = dao.card(id) ?: return
        saveCard(c.copy(deleted = true))
    }

    suspend fun deleteDeck(id: String) = db.withTransaction {
        val now = System.currentTimeMillis()
        val d = dao.deck(id) ?: return@withTransaction
        dao.upsertDeck(d.copy(deleted = true, dirty = true, updatedAt = now))
        dao.upsertCards(dao.cardsOf(id).map { it.copy(deleted = true, dirty = true, updatedAt = now) })
    }

    suspend fun restore(deck: Deck, cards: List<Card>) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.upsertDeck(deck.copy(deleted = false, dirty = true, updatedAt = now))
        dao.upsertCards(cards.map { it.copy(deleted = false, dirty = true, updatedAt = now) })
    }

    suspend fun cardsOf(deckId: String) = dao.cardsOf(deckId)
    suspend fun allCards() = dao.allCards()

    // ---------- review ----------

    /** Applies a rating and counts it towards today's log. Returns the rescheduled card. */
    suspend fun rate(card: Card, rating: Rating): Card = db.withTransaction {
        val now = System.currentTimeMillis()
        val next = Srs.rate(card, rating, now)
        dao.upsertCard(next.copy(updatedAt = now, dirty = true))
        val key = Srs.dayKey(now)
        val day = dao.day(key) ?: DayLog(key)
        dao.upsertDay(day.copy(
            reviews = day.reviews + 1,
            newCards = day.newCards + if (card.isNew) 1 else 0,
            again = day.again + if (rating == Rating.AGAIN) 1 else 0,
            updatedAt = now, dirty = true,
        ))
        next
    }

    /** Puts a card back exactly as it was before a rating (undo). */
    suspend fun undo(before: Card, rating: Rating) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.upsertCard(before.copy(updatedAt = now, dirty = true))
        val key = Srs.dayKey(now)
        val day = dao.day(key) ?: return@withTransaction
        dao.upsertDay(day.copy(
            reviews = (day.reviews - 1).coerceAtLeast(0),
            newCards = (day.newCards - if (before.isNew) 1 else 0).coerceAtLeast(0),
            again = (day.again - if (rating == Rating.AGAIN) 1 else 0).coerceAtLeast(0),
            updatedAt = now, dirty = true,
        ))
    }

    /** Cards due now, plus today's remaining allowance of new ones. */
    suspend fun dueCount(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val all = dao.allCards()
        val left = (newPerDay - (dao.day(Srs.dayKey(now))?.newCards ?: 0)).coerceAtLeast(0)
        all.count { Srs.isDue(it, now) } + minOf(left, all.count { it.isNew })
    }

    // ---------- sync ----------

    fun backendLabel(): String = store.label

    fun lastSync(): Long {
        val uid = auth.currentUid ?: return 0L
        return prefs.getLong("last_sync_$uid", 0L)
    }

    /** Push local changes, pull remote ones (last write wins). Null on success, else an error. */
    suspend fun sync(): String? = lock.withLock {
        val uid = auth.currentUid ?: return@withLock "Not signed in"
        withContext(Dispatchers.IO) {
            try {
                // Verify server reachability before pushing so offline writes don't hang in the SDK queue.
                store.ping()?.let { return@withContext it }

                for (d in dao.dirtyDecks()) {
                    if (d.deleted) store.delete(DECKS, d.id, d.updatedAt) else store.put(DECKS, RemoteDoc(d.id, d.toJson(), d.updatedAt))
                    dao.cleanDeck(d.id, d.updatedAt)
                }
                for (c in dao.dirtyCards()) {
                    if (c.deleted) store.delete(CARDS, c.id, c.updatedAt) else store.put(CARDS, RemoteDoc(c.id, c.toJson(), c.updatedAt))
                    dao.cleanCard(c.id, c.updatedAt)
                }
                for (d in dao.dirtyDays()) {
                    store.put(DAYS, RemoteDoc(d.day, d.toJson(), d.updatedAt))
                    dao.cleanDay(d.day, d.updatedAt)
                }
                dao.purgeDecks()
                dao.purgeCards()
                pull(uid, DECKS) { r ->
                    val local = dao.deck(r.id)
                    if (local != null && local.dirty && local.updatedAt > r.updatedAt) return@pull
                    if (r.deleted) { if (local != null) dao.upsertDeck(local.copy(deleted = true, dirty = false, updatedAt = r.updatedAt)) }
                    else dao.upsertDeck(Deck.fromJson(r.id, r.data, r.updatedAt))
                }
                pull(uid, CARDS) { r ->
                    val local = dao.card(r.id)
                    if (local != null && local.dirty && local.updatedAt > r.updatedAt) return@pull
                    if (r.deleted) { if (local != null) dao.upsertCard(local.copy(deleted = true, dirty = false, updatedAt = r.updatedAt)) }
                    else dao.upsertCard(Card.fromJson(r.id, r.data, r.updatedAt))
                }
                pull(uid, DAYS) { r ->
                    val local = dao.day(r.id)
                    if (local != null && local.dirty && local.updatedAt > r.updatedAt) return@pull
                    dao.upsertDay(DayLog.fromJson(r.id, r.data, r.updatedAt))
                }
                dao.purgeDecks()
                dao.purgeCards()
                prefs.edit().putLong("last_sync_$uid", System.currentTimeMillis()).apply()
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
        }
    }

    private suspend fun pull(uid: String, collection: String, apply: suspend (RemoteDoc) -> Unit) {
        val key = "pull_${uid}_$collection"
        val since = prefs.getLong(key, 0)
        var newest = since
        for (d in store.changesSince(collection, since)) {
            newest = maxOf(newest, d.updatedAt)
            apply(d)
        }
        prefs.edit().putLong(key, newest).apply()
    }

    companion object {
        const val DECKS = "flashcards_decks"
        const val CARDS = "flashcards_cards"
        const val DAYS = "flashcards_days"

        /** Older than anything a real edit can produce, so cloud copies always win over seeds. */
        private const val SEED_UPDATED_AT = 1L

        /** Text shared into Recall, waiting for the import preview screen. */
        val pendingImport = MutableStateFlow<String?>(null)

        @Volatile private var instance: FlashRepository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: FlashRepository(context.applicationContext).also { instance = it }
        }
    }
}
