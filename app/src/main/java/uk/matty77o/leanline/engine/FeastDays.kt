package uk.matty77o.leanline.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Feast days: the big eating days of the UK year (plus both Eids). On these days calories are blocked off: the
 * target is never cut for them, nothing eaten counts against the weekly balance, no forfeits, and every reward run
 * carries on. Anything eaten above a normal day is shared out gently over the week after (at most 10% of a day's
 * budget a day, and only if "Balance going over" is on); whatever doesn't fit in that week is let go.
 *
 * Every date is worked out for any year: Easter by the calendar rule, Eid from the Umm al-Qura calendar. The UK
 * often marks Eid a day later after a moon sighting, so each Eid covers two days.
 */
object FeastDays {
    data class Feast(val name: String, val emoji: String, val day: Long)

    const val RECOVERY_DAYS = 7
    const val CAP_SHARE = 0.10

    /** Easter Sunday (anonymous Gregorian algorithm). */
    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }

    /** Gregorian dates of a Hijri month/day falling in year [y]. */
    private fun hijri(y: Int, month: Int, day: Int): List<LocalDate> = runCatching {
        val h0 = java.time.chrono.HijrahDate.from(LocalDate.of(y, 1, 1)).get(java.time.temporal.ChronoField.YEAR)
        (h0..h0 + 1).mapNotNull { hy -> runCatching { LocalDate.from(java.time.chrono.HijrahDate.of(hy, month, day)) }.getOrNull() }
            .filter { it.year == y }
    }.getOrDefault(emptyList())

    fun forYear(y: Int): List<Feast> {
        val out = mutableListOf<Pair<String, LocalDate>>()
        fun add(n: String, d: LocalDate) { out += n to d }
        val e = easter(y)
        add("🌅 New Year's Day", LocalDate.of(y, 1, 1))
        add("🏴󠁧󠁢󠁳󠁣󠁴󠁿 Burns Night", LocalDate.of(y, 1, 25))
        add("💘 Valentine's Day", LocalDate.of(y, 2, 14))
        add("🥞 Pancake Day", e.minusDays(47))
        add("💐 Mother's Day", e.minusDays(21))
        add("🐣 Easter Sunday", e)
        add("🐣 Easter Monday", e.plusDays(1))
        add("👔 Father's Day", LocalDate.of(y, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY)))
        add("🏴󠁧󠁢󠁳󠁣󠁴󠁿 St Andrew's Day", LocalDate.of(y, 11, 30))
        add("🎄 Christmas Eve", LocalDate.of(y, 12, 24))
        add("🎅 Christmas Day", LocalDate.of(y, 12, 25))
        add("🎁 Boxing Day", LocalDate.of(y, 12, 26))
        add("🥂 Hogmanay", LocalDate.of(y, 12, 31))
        hijri(y, 10, 1).forEach { add("🌙 Eid al-Fitr", it); add("🌙 Eid al-Fitr", it.plusDays(1)) }
        hijri(y, 12, 10).forEach { add("🐑 Eid al-Adha", it); add("🐑 Eid al-Adha", it.plusDays(1)) }
        return out.map { (n, d) -> Feast(n.substringAfter(' '), n.substringBefore(' '), d.toEpochDay()) }
            .distinctBy { it.day }.sortedBy { it.day }
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<Int, List<Feast>>()
    private fun year(y: Int) = cache.getOrPut(y) { forYear(y) }

    /** The feast on [epochDay], or null. */
    fun on(epochDay: Long): Feast? {
        val y = LocalDate.ofEpochDay(epochDay).year
        return year(y).firstOrNull { it.day == epochDay }
    }
    fun isFeast(epochDay: Long) = on(epochDay) != null

    /** Feast days between two days, inclusive. */
    fun between(from: Long, to: Long): List<Feast> =
        (LocalDate.ofEpochDay(from).year..LocalDate.ofEpochDay(to).year).flatMap { year(it) }.filter { it.day in from..to }

    /** The next feast from [epochDay] on. */
    fun next(epochDay: Long): Feast? = between(epochDay, epochDay + 400).firstOrNull()

    /**
     * Feasts close together (within a week) share one recovery week, which starts the day after the last one.
     * Returns the feast days whose recovery covers [day], or empty.
     */
    fun recoveringFrom(day: Long): List<Long> {
        if (isFeast(day)) return emptyList()
        val recent = between(day - 60, day - 1).map { it.day }
        if (recent.isEmpty()) return emptyList()
        // Walk back from the last feast to group the cluster.
        val cluster = mutableListOf(recent.last())
        for (d in recent.dropLast(1).reversed()) { if (cluster.last() - d <= 7) cluster += d else break }
        val last = cluster.first()
        // A gap between feasts a few days apart (27–30 Dec) isn't recovery yet: it waits until after the last one.
        val nextFeast = between(day + 1, day + RECOVERY_DAYS).firstOrNull()
        if (nextFeast != null && nextFeast.day - last <= 7) return emptyList()
        return if (day - last in 1..RECOVERY_DAYS) cluster.sorted() else emptyList()
    }

    /**
     * How much to take off [day] to share out feast overeating: what was eaten above [baselineKcal] on the feast
     * days (only days with a real log, 800+ kcal), spread over the recovery week, capped at 10% of the budget.
     */
    fun recoveryKcal(day: Long, eatenByDay: Map<Long, Double>, baselineKcal: Double): Double {
        val feasts = recoveringFrom(day); if (feasts.isEmpty()) return 0.0
        val over = feasts.sumOf { d -> eatenByDay[d]?.takeIf { it >= 800.0 }?.let { (it - baselineKcal).coerceAtLeast(0.0) } ?: 0.0 }
        return minOf(over / RECOVERY_DAYS, baselineKcal * CAP_SHARE)
    }
}
