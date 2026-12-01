package com.muthukumar.recall.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToLong

enum class Rating(val label: String) { AGAIN("Again"), HARD("Hard"), GOOD("Good"), EASY("Easy") }

/**
 * A small SM-2 scheduler (the algorithm behind Anki), deterministic so it can be tested:
 * new cards go 1 / 2 / 4 days, then intervals grow by the card's ease. "Again" brings
 * the card back in 10 minutes (and later in the same session) and lowers its ease.
 */
object Srs {
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    const val MASTERED_DAYS = 21.0
    private const val DAY = 86_400_000L
    private const val RELEARN = 10 * 60_000L

    fun rate(c: Card, r: Rating, now: Long = System.currentTimeMillis()): Card {
        val first = c.reps == 0
        var ease = c.ease
        val days: Double = when (r) {
            Rating.AGAIN -> { ease -= 0.2; 0.0 }
            Rating.HARD -> { ease -= 0.15; if (first) 1.0 else max(c.intervalDays + 1, c.intervalDays * 1.2) }
            Rating.GOOD -> if (first) 2.0 else max(c.intervalDays + 1, c.intervalDays * ease)
            Rating.EASY -> { ease += 0.15; if (first) 4.0 else max(c.intervalDays + 2, c.intervalDays * ease * 1.3) }
        }
        val again = r == Rating.AGAIN
        return c.copy(
            ease = ease.coerceAtLeast(MIN_EASE),
            intervalDays = days,
            reps = if (again) 0 else c.reps + 1,
            lapses = if (again && c.reps > 0) c.lapses + 1 else c.lapses,
            dueAt = if (again) now + RELEARN else now + (days * DAY).roundToLong(),
            lastReviewedAt = now,
        )
    }

    /** "10m", "1d", "3w", "2mo": what each rating button promises. */
    fun preview(c: Card, r: Rating, now: Long = System.currentTimeMillis()): String {
        val ms = rate(c, r, now).dueAt - now
        val d = ms / DAY.toDouble()
        return when {
            d < 1 -> "${(ms / 60_000).coerceAtLeast(1)}m"
            d < 14 -> "${d.roundToLong()}d"
            d < 60 -> "${(d / 7).roundToLong()}w"
            d < 365 -> "${(d / 30).roundToLong()}mo"
            else -> "%.1fy".format(d / 365)
        }
    }

    fun isDue(c: Card, now: Long = System.currentTimeMillis()) = !c.isNew && c.dueAt <= now

    /** 0..1: how settled a card is, used for the deck mastery rings. */
    fun mastery(c: Card): Double = if (c.isNew) 0.0 else (c.intervalDays / MASTERED_DAYS).coerceIn(0.05, 1.0)

    fun dayKey(at: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toString()

    /** New cards still allowed today, given the daily limit and what today's log has used. */
    fun newLeft(days: Collection<DayLog>, limit: Int, now: Long = System.currentTimeMillis()): Int =
        (limit - (days.firstOrNull { it.day == dayKey(now) }?.newCards ?: 0)).coerceAtLeast(0)

    /** Consecutive days with reviews, ending today (or yesterday if today isn't done yet). */
    fun streak(days: Collection<DayLog>, today: LocalDate = LocalDate.now()): Int {
        val active = days.filter { it.reviews > 0 }.map { it.day }.toSet()
        var d = if (today.toString() in active) today else today.minusDays(1)
        var n = 0
        while (d.toString() in active) { n++; d = d.minusDays(1) }
        return n
    }
}
