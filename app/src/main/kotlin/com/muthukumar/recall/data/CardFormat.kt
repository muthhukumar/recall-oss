package com.muthukumar.recall.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.security.MessageDigest

/** A card as read from an import, before it's matched against what's already saved. */
data class CardDraft(
    val question: String,
    val answer: String,
    val explanation: String = "",
    val tags: List<String> = emptyList(),
    val timestamp: String = "",
    val source: Source? = null,
    /** Only in exports, so a round trip keeps identities. */
    val id: String = "",
    /** Only in exports too; a blank one never clears a card's saved deep dive. */
    val deepDive: String = "",
)

data class DeckDraft(
    val title: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val source: Source? = null,
    val cards: List<CardDraft> = emptyList(),
    val id: String = "",
)

sealed interface ParseResult {
    data class Ok(val decks: List<DeckDraft>, val skipped: List<String>) : ParseResult
    data class Error(val message: String) : ParseResult
}

/** What importing one deck will do: shown in the preview, then applied as is. */
data class ImportPlan(
    val deck: Deck,
    val deckIsNew: Boolean,
    val added: List<Card>,
    val updated: List<Card>,
    val unchanged: Int,
) {
    val changes get() = added + updated
}

/**
 * The `sefira-flashcards` v1 exchange format, shared by AI output, files and exports.
 * Parsing is forgiving because the text usually comes straight out of a chatbot:
 * code fences, chatter around the JSON, alias field names, bare card arrays.
 */
object CardFormat {
    const val FORMAT = "sefira-flashcards"
    const val VERSION = 1
    const val FILE_SUFFIX = ".flashcards.json"

    // ---------- parsing ----------

    fun parse(text: String): ParseResult {
        if (text.isBlank()) return ParseResult.Error("Nothing to import yet")
        var sawJson = false
        for (candidate in candidates(text)) {
            val value = firstJsonValue(candidate) ?: continue
            sawJson = true
            val skipped = mutableListOf<String>()
            val decks = decksFrom(value, skipped)
            if (decks.any { it.cards.isNotEmpty() }) return ParseResult.Ok(decks.filter { it.cards.isNotEmpty() }, skipped)
            if (skipped.isNotEmpty()) return ParseResult.Error(skipped.first())
        }
        return ParseResult.Error(
            if (sawJson) "Found JSON, but no cards with a question and an answer"
            else "No flash-card JSON found. Paste the AI's whole answer, or open the .json file.",
        )
    }

    /** Fenced blocks first (that's where chatbots put JSON), then the whole text. */
    private fun candidates(text: String): List<String> {
        val fenced = Regex("```[a-zA-Z]*\\s*\\n?([\\s\\S]*?)```").findAll(text).map { it.groupValues[1] }.toList()
        return fenced + text
    }

    private fun firstJsonValue(text: String): Any? {
        var tries = 0
        var i = 0
        while (i < text.length && tries < 25) {
            val c = text[i]
            if (c == '{' || c == '[') {
                tries++
                val v = runCatching { JSONTokener(text.substring(i)).nextValue() }.getOrNull()
                if (v is JSONObject || v is JSONArray) return v
            }
            i++
        }
        return null
    }

    private fun decksFrom(v: Any, skipped: MutableList<String>): List<DeckDraft> = when (v) {
        is JSONArray -> {
            val objs = (0 until v.length()).mapNotNull { v.optJSONObject(it) }
            if (objs.any { it.has("cards") || it.has("flashcards") }) objs.map { deckFrom(it, skipped) }
            else listOf(DeckDraft(title = "", cards = cardsFrom(v, skipped)))
        }
        is JSONObject -> {
            val decks = v.optJSONArray("decks")
            if (decks != null) (0 until decks.length()).mapNotNull { decks.optJSONObject(it) }.map { deckFrom(it, skipped) }
            else listOf(deckFrom(v, skipped))
        }
        else -> emptyList()
    }

    private fun deckFrom(o: JSONObject, skipped: MutableList<String>): DeckDraft {
        val meta = o.optJSONObject("deck") ?: o
        val source = sourceFrom(meta.opt("source")) ?: sourceFrom(o.opt("source"))
        val cards = cardsFrom(o.optJSONArray("cards") ?: o.optJSONArray("flashcards") ?: meta.optJSONArray("cards") ?: JSONArray(), skipped)
        return DeckDraft(
            title = meta.str("title", "name", "deck").ifBlank { source?.title.orEmpty() },
            description = meta.str("description", "summary"),
            tags = tagsFrom(meta.opt("tags")),
            source = source,
            cards = cards,
            id = meta.str("id"),
        )
    }

    private fun cardsFrom(a: JSONArray, skipped: MutableList<String>): List<CardDraft> =
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i)
            val q = o?.str("question", "q", "front", "prompt", "term").orEmpty()
            val ans = o?.str("answer", "a", "back", "definition").orEmpty()
            if (o == null || q.isBlank() || ans.isBlank()) {
                skipped += "Card ${i + 1}: " + when {
                    o == null -> "not an object"
                    q.isBlank() -> "no question"
                    else -> "no answer"
                }
                return@mapNotNull null
            }
            CardDraft(
                question = q,
                answer = ans,
                explanation = o.str("explanation", "why", "explain", "context", "notes", "note"),
                tags = tagsFrom(o.opt("tags")),
                timestamp = normalizeTimestamp(o.opt("timestamp") ?: o.opt("time") ?: o.opt("t")),
                source = sourceFrom(o.opt("source")),
                id = o.str("id"),
                deepDive = o.str("deepDive"),
            )
        }

    private fun JSONObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = opt(k)
            if (v is String && v.isNotBlank()) return v.trim()
        }
        return ""
    }

    private fun sourceFrom(v: Any?): Source? = when (v) {
        is JSONObject -> Source.fromJson(v)
        is String -> v.trim().takeIf { it.isNotEmpty() }?.let {
            if (it.startsWith("http")) Source(SourceKind.guess(it), url = it) else Source(SourceKind.OTHER, title = it)
        }
        else -> null
    }

    fun normalizeTag(t: String) = t.trim().removePrefix("#").trim().lowercase().replace(Regex("\\s+"), "-")

    private fun tagsFrom(v: Any?): List<String> = when (v) {
        is JSONArray -> v.strings()
        is String -> v.split(',')
        else -> emptyList()
    }.map(::normalizeTag).filter { it.isNotEmpty() }.distinct()

    /** "12:34", "1:02:03", 754 (seconds), "754" → "m:ss" / "h:mm:ss"; anything else → "". */
    fun normalizeTimestamp(v: Any?): String {
        val secs = when (v) {
            is Number -> v.toLong()
            is String -> {
                val s = v.trim()
                when {
                    s.isEmpty() -> return ""
                    s.all(Char::isDigit) -> s.toLong()
                    Regex("\\d{1,2}(:\\d{1,2}){1,2}").matches(s) -> s.split(':').fold(0L) { acc, p -> acc * 60 + p.toLong() }
                    else -> return ""
                }
            }
            else -> return ""
        }
        if (secs < 0) return ""
        val h = secs / 3600
        val m = (secs % 3600) / 60
        val s = secs % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun timestampSeconds(t: String): Long? =
        t.takeIf { Regex("\\d{1,2}(:\\d{2}){1,2}").matches(it) }?.split(':')?.fold(0L) { acc, p -> acc * 60 + p.toLong() }

    // ---------- identity & merging ----------

    fun youtubeId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val m = Regex("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})").find(url)
        return m?.groupValues?.get(1)
    }

    fun normalizeUrl(url: String): String = url.trim().lowercase()
        .substringBefore('#')
        .replace(Regex("^https?://"), "").removePrefix("www.")
        .replace(Regex("[?&]utm_[^&]*"), "")
        .trimEnd('/', '?', '&')

    /** Same source → same deck, so re-importing merges instead of duplicating. */
    fun deckId(title: String, source: Source?): String {
        youtubeId(source?.url)?.let { return "yt-$it" }
        source?.url?.takeIf { it.isNotBlank() }?.let { return "u-" + hash(normalizeUrl(it)).take(12) }
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(48)
        return "t-" + slug.ifBlank { hash(title).take(10) }
    }

    fun deckIdOf(draft: DeckDraft, title: String) = draft.id.ifBlank { deckId(draft.title.ifBlank { title }, draft.source) }

    fun cardId(deckId: String, question: String): String {
        val q = question.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        return "c-" + hash("$deckId|$q").take(16)
    }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun planImport(
        draft: DeckDraft,
        title: String,
        existingDeck: Deck?,
        existingCards: Map<String, Card>,
        now: Long = System.currentTimeMillis(),
    ): ImportPlan {
        val id = existingDeck?.id ?: deckIdOf(draft, title)
        val deck = (existingDeck ?: Deck(id = id, title = title, createdAt = now)).copy(
            title = title.ifBlank { existingDeck?.title ?: "Imported cards" },
            description = draft.description.ifBlank { existingDeck?.description.orEmpty() },
            tags = (existingDeck?.tags.orEmpty() + draft.tags).distinct(),
            source = draft.source ?: existingDeck?.source,
            deleted = false,
        )
        val added = mutableListOf<Card>()
        val updated = mutableListOf<Card>()
        var unchanged = 0
        val seen = HashSet<String>()
        for (d in draft.cards) {
            val cid = d.id.ifBlank { cardId(id, d.question) }
            if (!seen.add(cid)) continue
            val src = d.source?.takeIf { it != deck.source }
            val old = existingCards[cid]
            if (old == null || old.deleted) {
                added += Card(id = cid, deckId = id, question = d.question, answer = d.answer, explanation = d.explanation,
                    tags = d.tags, timestamp = d.timestamp, source = src, deepDive = d.deepDive, createdAt = now)
            } else {
                val next = old.copy(deckId = id, question = d.question, answer = d.answer, explanation = d.explanation,
                    tags = d.tags, timestamp = d.timestamp, source = src, deepDive = d.deepDive.ifBlank { old.deepDive })
                if (next == old) unchanged++ else updated += next
            }
        }
        return ImportPlan(deck, existingDeck == null || existingDeck.deleted, added, updated, unchanged)
    }

    // ---------- export ----------

    fun deckJson(deck: Deck, cards: List<Card>): JSONObject = JSONObject()
        .put("deck", JSONObject().put("id", deck.id).put("title", deck.title).put("description", deck.description)
            .put("tags", JSONArray(deck.tags)).put("source", deck.source?.toJson() ?: JSONObject.NULL))
        .put("cards", JSONArray(cards.sortedBy { it.createdAt }.map { c ->
            JSONObject().put("id", c.id).put("question", c.question).put("answer", c.answer).put("explanation", c.explanation)
                .put("tags", JSONArray(c.tags)).put("timestamp", c.timestamp).put("source", c.source?.toJson() ?: JSONObject.NULL)
                .apply { if (c.deepDive.isNotBlank()) put("deepDive", c.deepDive) }
        }))

    fun export(deck: Deck, cards: List<Card>): String =
        deckJson(deck, cards).let { o -> JSONObject().put("format", FORMAT).put("version", VERSION).put("deck", o["deck"]).put("cards", o["cards"]) }
            .toString(2)

    fun exportAll(decks: List<Pair<Deck, List<Card>>>): String = JSONObject()
        .put("format", FORMAT).put("version", VERSION)
        .put("decks", JSONArray(decks.map { (d, c) -> deckJson(d, c) }))
        .toString(2)

    /** Link that opens the source, at the card's moment for YouTube. */
    fun openUrl(source: Source?, timestamp: String): String? {
        val url = source?.url?.takeIf { it.isNotBlank() } ?: return null
        val secs = timestampSeconds(timestamp)
        val yt = youtubeId(url)
        return if (yt != null && secs != null) "https://www.youtube.com/watch?v=$yt&t=${secs}s" else url
    }

    // ---------- the prompt ----------

    val SCHEMA = """
{
  "format": "sefira-flashcards",
  "version": 1,
  "deck": {
    "title": "Short deck title",
    "description": "One-line summary of the source",
    "tags": ["topic"],
    "source": { "kind": "video", "title": "Real source title", "url": "https://…", "author": "Channel / author / @handle" }
  },
  "cards": [
    {
      "question": "A question that makes sense on its own",
      "answer": "Short answer",
      "explanation": "Why / context / example, or empty",
      "tags": ["topic"],
      "timestamp": "12:34",
      "source": null
    }
  ]
}
""".trim()

    /** The prompt to paste into any AI (Gemini, ChatGPT, Claude…), with the source filled in. */
    fun prompt(url: String, content: String = ""): String = buildString {
        appendLine("Source: ${url.trim().ifBlank { "(see the content below)" }}")
        if (content.isNotBlank()) {
            appendLine()
            appendLine("Content:")
            appendLine("<<<")
            appendLine(content.trim())
            appendLine(">>>")
        }
        appendLine()
        appendLine("The source may be a video, article, blog post, tweet or thread, Reddit comment, podcast or anything else.")
        appendLine("Turn everything worth remembering from it into flash cards for spaced-repetition study.")
        appendLine("Use the source itself if you can open it, otherwise the content above. If you can access neither, reply only:")
        appendLine("\"I can't access this — please paste its content.\" Never invent content.")
        appendLine()
        appendLine("Rules:")
        appendLine("- Cover every distinct idea, definition, number, name, step, comparison, trade-off and example. Don't pad, don't skip. Scale to the source: a short comment may give 2–5 cards, a dense 20-minute video 25–60.")
        appendLine("- One idea per card. Each question must make sense on its own, without the source.")
        appendLine("- Keep answers short (ideally under 20 words). Put reasoning, context or an example in \"explanation\" (1–3 sentences), or leave it \"\".")
        appendLine("- Vary the questions: what / why / how / when to use / X vs Y / what goes wrong if.")
        appendLine("- \"timestamp\": for video or audio only, where it's covered, as \"m:ss\" or \"h:mm:ss\". Otherwise, or if unsure, \"\". Never guess.")
        appendLine("- 1–3 lowercase tags per card, from a small consistent set.")
        appendLine("- deck.source: the real title, author/channel/handle, URL, and kind (video | article | post | podcast | book | other).")
        appendLine("- Card \"source\" stays null unless that card comes from a different source than the deck.")
        appendLine()
        appendLine("Reply with ONLY one ```json code block in exactly this shape, nothing before or after it:")
        appendLine()
        appendLine("```json")
        appendLine(SCHEMA)
        append("```")
    }

    /**
     * The prompt for studying a topic from what the AI knows, with no source to read. The deck
     * title is pinned to the topic so asking again merges into the same deck.
     */
    fun topicPrompt(topic: String, focus: String = ""): String = buildString {
        val t = topic.trim().split(Regex("\\s+")).joinToString(" ")
        appendLine("Topic: $t")
        if (focus.isNotBlank()) appendLine("Focus: ${focus.trim()}")
        appendLine()
        appendLine("Make a small set of flash cards for spaced-repetition study that captures what's most worth knowing about this topic.")
        appendLine()
        appendLine("Rules:")
        appendLine("- Use only well-established facts you're confident about. If you're unsure of something, leave it out. Never invent names, numbers or quotes.")
        appendLine("- Aim for 12–20 cards. Go up to 30 only if the topic is genuinely broad, and never more unless the Focus line asks for it. Fewer, better cards beat full coverage.")
        appendLine("- Include a card only if it's worth remembering in six months: the core ideas, key distinctions, and the trade-offs and mistakes people actually get wrong. Skip trivia, history, filler definitions and near-duplicates.")
        appendLine("- One idea per card. Each question must make sense on its own.")
        appendLine("- Keep answers short (ideally under 20 words). Put reasoning, context or an example in \"explanation\" (1–3 sentences), or leave it \"\".")
        appendLine("- Vary the questions: what / why / how / when to use / X vs Y / what goes wrong if.")
        appendLine("- 1–3 lowercase tags per card, from a small consistent set.")
        appendLine("- Before replying, count the cards. If there are more than 20 (30 for a broad topic) and the Focus line didn't ask for more, cut the weakest until there aren't.")
        appendLine("- deck.title is exactly \"$t\". deck.source and every card \"source\" are null; \"timestamp\" is always \"\".")
        appendLine()
        appendLine("Reply with ONLY one ```json code block in exactly this shape, nothing before or after it:")
        appendLine()
        appendLine("```json")
        appendLine(
            SCHEMA
                .replace("\"Short deck title\"", "\"" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .replace("\"One-line summary of the source\"", "\"One-line summary of what the deck covers\"")
                .replace("{ \"kind\": \"video\", \"title\": \"Real source title\", \"url\": \"https://…\", \"author\": \"Channel / author / @handle\" }", "null")
                .replace("\"12:34\"", "\"\""),
        )
        append("```")
    }

    // ---------- going deeper on one card ----------

    /** Asks any AI for a Markdown write-up on one card, to paste back and keep with it. */
    fun deepDivePrompt(card: Card, deck: Deck?): String = buildString {
        appendLine("I'm studying with flash cards and want to understand this one in depth.")
        appendLine()
        deck?.title?.takeIf { it.isNotBlank() }?.let { appendLine("Deck: $it") }
        appendLine("Question: ${card.question.trim()}")
        appendLine("Answer: ${card.answer.trim()}")
        if (card.explanation.isNotBlank()) appendLine("Explanation: ${card.explanation.trim()}")
        (card.source ?: deck?.source)?.let { s ->
            appendLine("Source: " + listOf(s.title, s.author, s.url).filter { it.isNotBlank() }.joinToString(" · "))
        }
        appendLine()
        appendLine("Write an in-depth explanation that I'll save with the card and reread on my phone. Use these Markdown sections, skipping any that don't fit the topic:")
        appendLine("- \"## In short\": 2–3 sentences in plain words.")
        appendLine("- \"## How it works\": the idea or mechanism step by step. Explain any jargon the first time it appears.")
        appendLine("- \"## Example\": one concrete, realistic example (numbers, a scenario, or a short code block if the topic is code).")
        appendLine("- \"## Why it matters\": when it's used, and the trade-offs.")
        appendLine("- \"## Common mix-ups\": 2–4 bullets on misconceptions or things it's confused with, and how they differ.")
        appendLine("- \"## Remember\": 3 short bullets worth memorising.")
        appendLine("If the card's answer is wrong or oversimplified, start with \"## Correction\" saying what's off.")
        appendLine()
        appendLine("Style: plain, friendly English; short paragraphs; **bold** key terms; bullets, and a small table only where it really helps. Under 600 words. Use only well-established facts and say when something is uncertain.")
        appendLine()
        append("Reply with only the write-up in Markdown: no greeting, no title above the first section, and no follow-up questions or offers at the end.")
    }

    /** Tidies a pasted AI reply: drops a wrapping ```markdown fence and stray whitespace. */
    fun cleanDeepDive(text: String): String {
        val t = text.replace("\r\n", "\n").trim()
        val fenced = Regex("^```(?:markdown|md)?\\s*\\n([\\s\\S]*?)\\n```$").find(t)
        return (fenced?.groupValues?.get(1) ?: t).trim()
    }
}
