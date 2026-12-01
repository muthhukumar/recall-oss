package com.muthukumar.recall

import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.DayLog
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.data.ParseResult
import com.muthukumar.recall.data.Rating
import com.muthukumar.recall.data.Source
import com.muthukumar.recall.data.SourceKind
import com.muthukumar.recall.data.Srs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class FlashcardsTest {
    private fun ok(text: String) = CardFormat.parse(text) as ParseResult.Ok

    // ---------- parsing ----------

    @Test fun parsesChattyFencedGeminiAnswer() {
        val text = """
            Sure! Here are your flash cards for the video:

            ```json
            {
              "format": "sefira-flashcards", "version": 1,
              "deck": { "title": "Caching 101", "tags": ["System Design"],
                "source": { "kind": "video", "title": "Caching explained", "url": "https://youtu.be/dQw4w9WgXcQ", "author": "ByteByteGo" } },
              "cards": [
                { "question": "What is a cache hit?", "answer": "Data found in the cache", "explanation": "", "tags": ["caching"], "timestamp": "1:05", "source": null },
                { "question": "What is write-through?", "answer": "Write cache and DB together", "timestamp": "" }
              ]
            }
            ```
            Let me know if you want more!
        """.trimIndent()
        val r = ok(text)
        assertEquals(1, r.decks.size)
        val d = r.decks[0]
        assertEquals("Caching 101", d.title)
        assertEquals(listOf("system-design"), d.tags)
        assertEquals(SourceKind.VIDEO, d.source!!.kind)
        assertEquals(2, d.cards.size)
        assertEquals("1:05", d.cards[0].timestamp)
    }

    @Test fun parsesAliasesAndBareArrays() {
        val r = ok("""[{"front":"Q1","back":"A1","why":"because","tags":"a, #B"},{"q":"Q2","a":"A2"},{"q":"no answer"}]""")
        val cards = r.decks.single().cards
        assertEquals(2, cards.size)
        assertEquals("because", cards[0].explanation)
        assertEquals(listOf("a", "b"), cards[0].tags)
        assertEquals(listOf("Card 3: no answer"), r.skipped)
    }

    @Test fun parsesUnfencedJsonWithChatterAndMultipleDecks() {
        val r = ok("""Here you go: {"decks":[{"deck":{"title":"A"},"cards":[{"question":"x","answer":"y"}]},{"title":"B","cards":[{"question":"z","answer":"w"}]}]} hope that helps""")
        assertEquals(listOf("A", "B"), r.decks.map { it.title })
    }

    @Test fun reportsUsefulErrors() {
        assertTrue(CardFormat.parse("I can't access this — please paste its content.") is ParseResult.Error)
        val e = CardFormat.parse("""{"cards":[{"question":"only"}]}""") as ParseResult.Error
        assertTrue(e.message, e.message.contains("no answer"))
    }

    @Test fun sourceStringsAndKindGuessing() {
        val r = ok("""{"deck":{"title":"T","source":"https://www.reddit.com/r/x/comments/1"},"cards":[{"question":"q","answer":"a"}]}""")
        assertEquals(SourceKind.POST, r.decks[0].source!!.kind)
        assertEquals(SourceKind.ARTICLE, SourceKind.guess("https://martinfowler.com/articles/x.html"))
        assertEquals(SourceKind.PODCAST, SourceKind.parse("episode"))
    }

    @Test fun normalizesTimestamps() {
        assertEquals("12:34", CardFormat.normalizeTimestamp("12:34"))
        assertEquals("1:02:03", CardFormat.normalizeTimestamp("1:02:03"))
        assertEquals("12:34", CardFormat.normalizeTimestamp(754))
        assertEquals("", CardFormat.normalizeTimestamp("around the middle"))
        assertEquals(754L, CardFormat.timestampSeconds("12:34"))
    }

    // ---------- identity & merging ----------

    @Test fun deckIdsFollowTheSource() {
        assertEquals("yt-dQw4w9WgXcQ", CardFormat.deckId("x", Source(url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=30s")))
        assertEquals("yt-dQw4w9WgXcQ", CardFormat.deckId("y", Source(url = "https://youtu.be/dQw4w9WgXcQ")))
        assertEquals(
            CardFormat.deckId("a", Source(url = "https://Example.com/post/?utm_source=x")),
            CardFormat.deckId("b", Source(url = "http://www.example.com/post")),
        )
        assertEquals("t-system-design-caching", CardFormat.deckId("System Design: Caching", null))
        assertEquals(CardFormat.cardId("d", "What is X?"), CardFormat.cardId("d", "what is x"))
    }

    @Test fun reimportMergesAndKeepsProgress() {
        val draft = ok("""{"deck":{"title":"T"},"cards":[{"question":"q1","answer":"a1"},{"question":"q2","answer":"a2"},{"question":"Q1!","answer":"dup"}]}""").decks[0]
        val first = CardFormat.planImport(draft, "T", null, emptyMap(), now = 1)
        assertTrue(first.deckIsNew)
        assertEquals(2, first.added.size) // "Q1!" is the same question as "q1"

        val studied = first.added.map { Srs.rate(it, Rating.GOOD, now = 10) }.associateBy { it.id }
        val again = CardFormat.planImport(draft, "T", first.deck, studied, now = 20)
        assertTrue(!again.deckIsNew)
        assertEquals(0, again.added.size)
        assertEquals(0, again.updated.size)
        assertEquals(2, again.unchanged)

        val edited = ok("""{"deck":{"title":"T"},"cards":[{"question":"q1","answer":"better"},{"question":"q3","answer":"a3"}]}""").decks[0]
        val third = CardFormat.planImport(edited, "T", first.deck, studied, now = 30)
        assertEquals(1, third.added.size)
        val updated = third.updated.single()
        assertEquals("better", updated.answer)
        assertEquals(1, updated.reps) // progress kept
    }

    @Test fun exportRoundTripsExactly() {
        val src = Source(SourceKind.ARTICLE, "Post", "https://example.com/p", "Ann")
        val draft = ok("""{"deck":{"title":"Round","description":"d","source":{"kind":"article","title":"Post","url":"https://example.com/p","author":"Ann"}},
            "cards":[{"question":"q","answer":"a","explanation":"e","tags":["t"]},{"question":"q2","answer":"a2","source":{"kind":"video","url":"https://youtu.be/dQw4w9WgXcQ"},"timestamp":"0:30"}]}""").decks[0]
        val plan = CardFormat.planImport(draft, draft.title, null, emptyMap(), now = 5)
        assertEquals(src, plan.deck.source)
        assertNull(plan.added[0].source) // same as deck → stored once
        val json = CardFormat.export(plan.deck, plan.added)
        val back = ok(json).decks.single()
        val replan = CardFormat.planImport(back, back.title, plan.deck, plan.added.associateBy { it.id }, now = 9)
        assertEquals(0, replan.added.size)
        assertEquals(0, replan.updated.size)
        assertEquals(2, replan.unchanged)
    }

    @Test fun youtubeLinksOpenAtTheTimestamp() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=75s", CardFormat.openUrl(Source(url = "https://youtu.be/dQw4w9WgXcQ"), "1:15"))
        assertEquals("https://x.com/a/status/1", CardFormat.openUrl(Source(url = "https://x.com/a/status/1"), "1:15"))
        assertNull(CardFormat.openUrl(Source(title = "A book"), ""))
    }

    @Test fun promptCarriesTheSourceAndFormat() {
        val p = CardFormat.prompt("https://youtu.be/abc", "transcript here")
        assertTrue(p.startsWith("Source: https://youtu.be/abc"))
        assertTrue("transcript here" in p)
        assertTrue("\"format\": \"sefira-flashcards\"" in p)
        // The schema inside the prompt is itself importable once filled in.
        assertTrue(CardFormat.parse(p) is ParseResult.Ok)
    }

    @Test fun topicPromptPinsTheTitleAndIsImportable() {
        val p = CardFormat.topicPrompt("  Kubernetes   networking ", "beginner, focus on Services")
        assertTrue(p.startsWith("Topic: Kubernetes networking\nFocus: beginner, focus on Services\n"))
        assertTrue("\"title\": \"Kubernetes networking\"" in p)
        assertTrue("Real source title" !in p)
        val r = CardFormat.parse(p) as ParseResult.Ok
        assertNull(r.decks.first().source)
        assertTrue("Focus:" !in CardFormat.topicPrompt("Go"))
    }

    // ---------- scheduling ----------

    @Test fun srsIntervalsGrowAndAgainResets() {
        val day = 86_400_000L
        val c = Card(id = "c", deckId = "d", question = "q", answer = "a")
        assertTrue(c.isNew)
        val good = Srs.rate(c, Rating.GOOD, now = 0)
        assertEquals(2 * day, good.dueAt)
        assertEquals(1, good.reps)
        val good2 = Srs.rate(good, Rating.GOOD, now = good.dueAt)
        assertEquals(5.0, good2.intervalDays, 0.001) // 2 × 2.5
        val easy = Srs.rate(c, Rating.EASY, now = 0)
        assertEquals(4.0, easy.intervalDays, 0.001)
        assertTrue(easy.ease > c.ease)
        val lapse = Srs.rate(good2, Rating.AGAIN, now = 100)
        assertEquals(0, lapse.reps)
        assertEquals(1, lapse.lapses)
        assertEquals(100 + 10 * 60_000L, lapse.dueAt)
        assertTrue(lapse.ease >= Srs.MIN_EASE)
        assertEquals("10m", Srs.preview(good2, Rating.AGAIN, now = 0))
        assertEquals("2d", Srs.preview(c, Rating.GOOD, now = 0))
    }

    @Test fun streakCountsBackFromTodayOrYesterday() {
        val today = LocalDate.of(2026, 10, 20)
        val logs = listOf("2026-10-19", "2026-10-18", "2026-10-16").map { DayLog(it, reviews = 3) }
        assertEquals(2, Srs.streak(logs, today))
        assertEquals(3, Srs.streak(logs + DayLog("2026-10-20", reviews = 1), today))
        assertEquals(0, Srs.streak(listOf(DayLog("2026-10-17", reviews = 1)), today))
    }

    // ---------- starter decks ----------

    @Test fun everySeedDeckParsesCleanly() {
        val dir = listOf(File("src/main/assets/seed"), File("app/src/main/assets/seed")).first { it.isDirectory }
        val files = dir.listFiles { f -> f.name.endsWith(CardFormat.FILE_SUFFIX) }!!.sorted()
        assertEquals(6, files.size)
        var total = 0
        val ids = HashSet<String>()
        for (f in files) {
            val r = ok(f.readText())
            assertTrue("${f.name}: ${r.skipped}", r.skipped.isEmpty())
            val d = r.decks.single()
            val plan = CardFormat.planImport(d, d.title, null, emptyMap())
            assertTrue(f.name, ids.add(plan.deck.id))
            assertEquals("${f.name} has duplicate questions", d.cards.size, plan.added.size)
            total += d.cards.size
        }
        assertTrue("only $total seed cards", total >= 140)
    }

    // ---------- deep dives ----------

    @Test fun deepDiveSurvivesExportAndABlankReimportKeepsIt() {
        val deck = Deck(id = "t-x", title = "X")
        val card = Card(id = "c-1", deckId = "t-x", question = "Q?", answer = "A", deepDive = "## In short\nMore.")
        val draft = ok(CardFormat.export(deck, listOf(card))).decks.single()
        assertEquals("## In short\nMore.", draft.cards.single().deepDive)
        val plan = CardFormat.planImport(draft.copy(cards = draft.cards.map { it.copy(deepDive = "") }), "X", deck, mapOf(card.id to card))
        assertEquals(1, plan.unchanged)
    }

    @Test fun deepDivePromptAndCleaning() {
        val p = CardFormat.deepDivePrompt(Card(id = "c", deckId = "d", question = "What is RAG?", answer = "Search, then answer", explanation = "Open book"), null)
        assertTrue(p.contains("Question: What is RAG?") && p.contains("Explanation: Open book") && p.contains("## In short"))
        assertEquals("## In short\nHi", CardFormat.cleanDeepDive("```markdown\n## In short\nHi\n```\n"))
        assertEquals("## A\n```kotlin\nx\n```", CardFormat.cleanDeepDive("  ## A\n```kotlin\nx\n```  "))
    }
}
