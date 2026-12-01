package com.muthukumar.recall.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muthukumar.recall.data.AuthRepository
import com.muthukumar.recall.data.AuthState
import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.DayLog
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.data.DeckDraft
import com.muthukumar.recall.data.FlashRepository
import com.muthukumar.recall.data.ImportPlan
import com.muthukumar.recall.data.ParseResult
import com.muthukumar.recall.data.Rating
import com.muthukumar.recall.data.ScheduledTopic
import com.muthukumar.recall.data.Srs
import com.muthukumar.recall.data.TopicQueue
import com.muthukumar.recall.notify.ReviewReminder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a review covers. */
sealed interface Scope {
    data object All : Scope
    data class OfDeck(val id: String) : Scope
    data class OfTag(val tag: String) : Scope
}

data class DeckStats(val total: Int, val due: Int, val new: Int, val mastery: Float)

data class Overview(
    val dueReviews: Int,
    val newToday: Int,
    val streak: Int,
    val reviewedToday: Int,
    val total: Int,
    val stats: Map<String, DeckStats>,
    val tags: List<Pair<String, Int>>,
    val nextDueAt: Long?,
) {
    val due get() = dueReviews + newToday
}

data class Session(
    val scope: Scope,
    val practice: Boolean,
    val queue: List<String>,
    val index: Int = 0,
    val reviewed: Int = 0,
    val again: Int = 0,
    /** For undo: the card before the last rating, and the rating. */
    val last: Pair<Card, Rating>? = null,
) {
    val done get() = index >= queue.size
    val currentId get() = queue.getOrNull(index)
}

data class PreviewDeck(val draft: DeckDraft, val title: String, val plan: ImportPlan)

data class ImportPreview(val decks: List<PreviewDeck>, val skipped: List<String>, val error: String?) {
    val total get() = decks.sumOf { it.plan.added.size + it.plan.updated.size }
}

class FlashViewModel(app: Application) : AndroidViewModel(app) {
    val auth = AuthRepository.get(app)
    val repo = FlashRepository.get(app)

    val authState: StateFlow<AuthState> = auth.state
    val userEmail: String get() = auth.currentEmail.orEmpty()

    val decks: StateFlow<List<Deck>?> = repo.decks.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val cards: StateFlow<List<Card>> = repo.cards.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val days: StateFlow<List<DayLog>> = repo.days.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Ticks so "due" counts stay right while the screen is open. */
    private val clock = flow { while (true) { emit(System.currentTimeMillis()); delay(30_000) } }
    private val newPerDay = MutableStateFlow(repo.newPerDay)

    val overview: StateFlow<Overview?> = combine(cards, days, decks, clock, newPerDay) { cs, ds, dk, now, limit ->
        if (dk == null) null else overviewOf(cs, ds, now, limit)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _session = MutableStateFlow<Session?>(null)
    val session = _session.asStateFlow()

    private val _preview = MutableStateFlow<ImportPreview?>(null)
    val preview = _preview.asStateFlow()

    private val queue = TopicQueue(app)
    private val _topics = MutableStateFlow<List<ScheduledTopic>?>(null)
    val topics = _topics.asStateFlow()
    private val _topicsError = MutableStateFlow<String?>(null)
    val topicsError = _topicsError.asStateFlow()
    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            auth.state.collect { state ->
                if (state is AuthState.SignedIn) {
                    repo.prepareForUser(state.uid)
                    sync(quiet = true)
                }
            }
        }
    }

    fun consumeMessage() { _message.value = null }
    fun say(text: String) { _message.value = text }

    fun signOut() {
        previewJob?.cancel()
        _session.value = null
        _preview.value = null
        _topics.value = null
        _topicsError.value = null
        auth.signOut()
    }

    fun sync(quiet: Boolean = false) {
        if (_syncing.value || auth.currentUid == null) return
        viewModelScope.launch {
            _syncing.value = true
            val err = repo.sync()
            _syncing.value = false
            if (!quiet || err != null) _message.value = if (err != null) "Sync failed: $err" else "Synced with ${repo.backendLabel()}"
        }
    }

    // ---------- overview ----------

    private fun overviewOf(cs: List<Card>, ds: List<DayLog>, now: Long, limit: Int): Overview {
        val today = ds.firstOrNull { it.day == Srs.dayKey(now) }
        val newLeft = Srs.newLeft(ds, limit, now)
        val stats = cs.groupBy { it.deckId }.mapValues { (_, list) ->
            DeckStats(
                total = list.size,
                due = list.count { Srs.isDue(it, now) },
                new = list.count { it.isNew },
                mastery = if (list.isEmpty()) 0f else (list.sumOf { Srs.mastery(it) } / list.size).toFloat(),
            )
        }
        val tags = cs.flatMap { it.tags }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        return Overview(
            dueReviews = cs.count { Srs.isDue(it, now) },
            newToday = minOf(newLeft, cs.count { it.isNew }),
            streak = Srs.streak(ds),
            reviewedToday = today?.reviews ?: 0,
            total = cs.size,
            stats = stats,
            tags = tags,
            nextDueAt = cs.filter { !it.isNew && it.dueAt > now }.minOfOrNull { it.dueAt },
        )
    }

    private fun inScope(c: Card, s: Scope) = when (s) {
        Scope.All -> true
        is Scope.OfDeck -> c.deckId == s.id
        is Scope.OfTag -> s.tag in c.tags
    }

    /** How many cards a normal (non-practice) review of [scope] would show right now. */
    fun dueIn(scope: Scope): Int = queueFor(scope, practice = false).size

    private fun queueFor(scope: Scope, practice: Boolean): List<String> {
        val now = System.currentTimeMillis()
        val pool = cards.value.filter { inScope(it, scope) }
        if (practice) return pool.shuffled().map { it.id }
        val ov = overview.value
        val newLeft = ov?.newToday ?: repo.newPerDay
        val due = pool.filter { Srs.isDue(it, now) }.sortedBy { it.dueAt }
        val fresh = pool.filter { it.isNew }.sortedBy { it.createdAt }.take(newLeft)
        // Mix new cards in among reviews rather than leaving them all to the end.
        val out = mutableListOf<String>()
        val step = if (fresh.isEmpty()) Int.MAX_VALUE else maxOf(1, due.size / fresh.size)
        var f = 0
        due.forEachIndexed { i, c ->
            out += c.id
            if ((i + 1) % step == 0 && f < fresh.size) out += fresh[f++].id
        }
        while (f < fresh.size) out += fresh[f++].id
        return out
    }

    // ---------- review ----------

    /** Starts a review; returns false when there's nothing to show. */
    fun start(scope: Scope, practice: Boolean = false): Boolean {
        val q = queueFor(scope, practice)
        if (q.isEmpty()) return false
        _session.value = Session(scope, practice, q)
        return true
    }

    fun card(id: String?): Card? = id?.let { i -> cards.value.firstOrNull { it.id == i } }

    fun rate(r: Rating) {
        val s = _session.value ?: return
        val c = card(s.currentId) ?: run { _session.value = s.copy(index = s.index + 1); return }
        // "Again" comes back a few cards later in this same session.
        val queue = if (r == Rating.AGAIN) s.queue.toMutableList().apply { add(minOf(s.index + 4, size), c.id) } else s.queue
        _session.value = s.copy(
            queue = queue, index = s.index + 1, reviewed = s.reviewed + 1,
            again = s.again + if (r == Rating.AGAIN) 1 else 0, last = c to r,
        )
        if (!s.practice) viewModelScope.launch { repo.rate(c, r) }
    }

    fun undo() {
        val s = _session.value ?: return
        val (before, r) = s.last ?: return
        val queue = if (r == Rating.AGAIN) s.queue.toMutableList().apply {
            val again = indexOfLast { it == before.id }
            if (again > s.index - 1) removeAt(again)
        } else s.queue
        _session.value = s.copy(queue = queue, index = s.index - 1, reviewed = s.reviewed - 1,
            again = s.again - if (r == Rating.AGAIN) 1 else 0, last = null)
        if (!s.practice) viewModelScope.launch { repo.undo(before, r) }
    }

    fun endSession() {
        val practiced = _session.value?.practice ?: true
        _session.value = null
        if (!practiced) sync(quiet = true)
    }

    // ---------- import ----------

    fun previewImport(text: String, titles: Map<Int, String> = emptyMap()) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(150) // typing/pasting settles first
            _preview.value = when (val r = CardFormat.parse(text)) {
                is ParseResult.Error -> if (text.isBlank()) null else ImportPreview(emptyList(), emptyList(), r.message)
                is ParseResult.Ok -> ImportPreview(
                    r.decks.mapIndexed { i, d ->
                        val title = titles[i] ?: d.title.ifBlank { "Imported cards" }
                        PreviewDeck(d, title, repo.plan(d, title))
                    },
                    r.skipped, null,
                )
            }
        }
    }

    fun clearPreview() { previewJob?.cancel(); _preview.value = null }

    /** Saves the previewed decks; returns the first deck's id so the UI can open it. */
    fun confirmImport(onDone: (String?) -> Unit) {
        val p = _preview.value ?: return
        viewModelScope.launch {
            repo.apply(p.decks.map { it.plan })
            val added = p.decks.sumOf { it.plan.added.size }
            val updated = p.decks.sumOf { it.plan.updated.size }
            _message.value = buildString {
                append("Imported $added new card${if (added == 1) "" else "s"}")
                if (updated > 0) append(", updated $updated")
            }
            _preview.value = null
            onDone(p.decks.firstOrNull()?.plan?.deck?.id)
            sync(quiet = true)
        }
    }

    // ---------- editing ----------

    fun saveCard(c: Card) = viewModelScope.launch { repo.saveCard(c); sync(quiet = true) }

    /** Stores (or with "" removes) a card's deep dive on the latest copy of the card. */
    fun saveDeepDive(id: String, text: String) {
        val c = card(id) ?: return
        saveCard(c.copy(deepDive = text))
        say(if (text.isBlank()) "Deep dive removed" else "Saved to the card")
    }

    fun deleteCard(c: Card) = viewModelScope.launch {
        repo.deleteCard(c.id)
        _message.value = "Card deleted"
        sync(quiet = true)
    }

    fun saveDeck(d: Deck) = viewModelScope.launch { repo.saveDeck(d); sync(quiet = true) }

    private var lastDeleted: Pair<Deck, List<Card>>? = null

    fun deleteDeck(d: Deck) = viewModelScope.launch {
        lastDeleted = d to repo.cardsOf(d.id)
        repo.deleteDeck(d.id)
        _message.value = "Deleted “${d.title}”"
        sync(quiet = true)
    }

    fun undoDeleteDeck() {
        val (d, cs) = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch { repo.restore(d, cs); sync(quiet = true) }
    }

    fun newDeckId(title: String): String {
        val base = CardFormat.deckId(title, null)
        val taken = decks.value.orEmpty().map { it.id }.toSet()
        return if (base !in taken) base else "$base-${System.currentTimeMillis().toString(36)}"
    }

    // ---------- export ----------

    suspend fun exportDeck(d: Deck): String = CardFormat.export(d, repo.cardsOf(d.id))

    suspend fun exportAll(): String {
        val all = repo.allCards().groupBy { it.deckId }
        return CardFormat.exportAll(decks.value.orEmpty().map { it to all[it.id].orEmpty() })
    }

    // ---------- settings ----------

    fun setNewPerDay(n: Int) { repo.newPerDay = n; newPerDay.value = n }

    fun setReminder(on: Boolean, minutes: Int = repo.reminderAt) {
        repo.reminderOn = on
        repo.reminderAt = minutes
        ReviewReminder.schedule(getApplication())
    }

    // ---------- scheduled topics ----------

    /** Reloads the queue. A topic that left it without failing became a deck: sync to fetch it. */
    fun refreshTopics() {
        viewModelScope.launch {
            val before = _topics.value
            runCatching { queue.list() }
                .onSuccess { now ->
                    _topics.value = now
                    _topicsError.value = null
                    if (before != null && before.any { b -> now.none { it.id == b.id } }) sync(quiet = true)
                }
                .onFailure { _topicsError.value = "Couldn't load the queue: ${it.message ?: "offline"}" }
        }
    }

    fun scheduleTopic(topic: String, focus: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            runCatching { queue.add(topic, focus) }
                .onSuccess { t -> _topics.value = _topics.value.orEmpty() + t; say("Scheduled “${t.topic}”") }
                .onFailure { say("Couldn't schedule it: ${it.message ?: "offline"}") }
        }
    }

    fun removeTopic(t: ScheduledTopic) {
        _topics.value = _topics.value?.filterNot { it.id == t.id }
        viewModelScope.launch {
            runCatching { queue.remove(t) }.onFailure { say("Couldn't remove it: ${it.message}"); refreshTopics() }
        }
    }

    fun retryTopic(t: ScheduledTopic) {
        _topics.value = _topics.value?.map { if (it.id == t.id) it.copy(status = ScheduledTopic.QUEUED, error = "") else it }
        viewModelScope.launch {
            runCatching { queue.retry(t) }.onFailure { say("Couldn't retry: ${it.message}"); refreshTopics() }
        }
    }
}
