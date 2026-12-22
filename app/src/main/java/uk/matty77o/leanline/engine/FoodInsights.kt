package uk.matty77o.leanline.engine

/** Where a nutrient comes from, how days of the week compare, and when you eat. Facts from the diary, no advice. */
object FoodInsights {
    data class Entry(val day: Long, val minute: Int, val name: String, val value: Double)
    data class Source(val name: String, val amount: Double, val share: Double, val times: Int)

    /** Top foods for one nutrient (entries carry that nutrient's amount), merged by name. */
    fun topSources(entries: List<Entry>, n: Int = 5): List<Source> {
        val total = entries.sumOf { it.value }.takeIf { it > 0 } ?: return emptyList()
        return entries.groupBy { clean(it.name) }.map { (k, l) -> Source(l.first().name.trim(), l.sumOf { it.value }, l.sumOf { it.value } / total, l.size) }
            .filter { it.amount > 0 }.sortedByDescending { it.amount }.take(n)
    }
    private fun clean(s: String) = s.lowercase().replace(Regex("\\s+"), " ").trim()

    /** Daily totals for the days that have anything logged. */
    fun daily(entries: List<Entry>): Map<Long, Double> = entries.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.value } }

    /** Average per weekday (1 = Monday … 7 = Sunday), only days with something logged. */
    fun byWeekday(daily: Map<Long, Double>): Map<Int, Double> =
        daily.entries.groupBy { java.time.LocalDate.ofEpochDay(it.key).dayOfWeek.value }.mapValues { (_, l) -> l.map { it.value }.average() }

    data class Timing(val avgFirst: Int?, val avgLast: Int?, val lateSharePct: Double?, val weekdayKcal: Double?, val weekendKcal: Double?,
                      val lateDays: Int, val otherDays: Int, val trendAfterLate: Double?, val trendAfterOther: Double?)

    /**
     * Meal timing from kcal entries. Late = last food at 9pm or later. [trend] maps a day to its trend weight, so the
     * change to the next morning can be compared between late and other days (only shown with 5+ of each).
     */
    fun timing(entries: List<Entry>, trend: Map<Long, Double>): Timing {
        val days = entries.groupBy { it.day }.filterValues { l -> l.sumOf { it.value } >= 800 }
        if (days.isEmpty()) return Timing(null, null, null, null, null, 0, 0, null, null)
        val first = days.values.map { l -> l.minOf { it.minute } }; val last = days.values.map { l -> l.maxOf { it.minute } }
        val total = days.values.sumOf { l -> l.sumOf { it.value } }
        val after8 = days.values.sumOf { l -> l.filter { it.minute >= 20 * 60 }.sumOf { it.value } }
        val weekend = days.filterKeys { java.time.LocalDate.ofEpochDay(it).dayOfWeek.value >= 6 }.values.map { l -> l.sumOf { it.value } }
        val weekday = days.filterKeys { java.time.LocalDate.ofEpochDay(it).dayOfWeek.value < 6 }.values.map { l -> l.sumOf { it.value } }
        val late = days.filterValues { l -> l.maxOf { it.minute } >= 21 * 60 }.keys
        val other = days.keys - late
        fun change(ds: Set<Long>) = ds.mapNotNull { d -> val a = trend[d]; val b = trend[d + 1]; if (a != null && b != null) b - a else null }
        val cl = change(late); val co = change(other)
        return Timing(first.average().toInt(), last.average().toInt(), after8 / total * 100, weekday.takeIf { it.isNotEmpty() }?.average(),
            weekend.takeIf { it.isNotEmpty() }?.average(), late.size, other.size,
            cl.takeIf { it.size >= 5 && co.size >= 5 }?.average(), co.takeIf { it.size >= 5 && cl.size >= 5 }?.average())
    }
}

/** A live fasting timer on your eating window: when you last ate, how long you've fasted, when the window opens or closes. */
object FastingTimer {
    data class State(val eatingNow: Boolean, val fastedMin: Long?, val nextChangeMin: Long, val windowStart: Int, val windowEnd: Int, val targetFastMin: Long)

    /** [lastFoodMs] = latest logged food; [startMin] window start (minutes after midnight); [hours] window length. */
    fun state(nowMs: Long, lastFoodMs: Long?, startMin: Int, hours: Int, zone: java.time.ZoneId): State {
        val end = (startMin + hours * 60) % 1440
        val z = java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
        val m = z.hour * 60 + z.minute
        val inside = if (startMin <= end) m in startMin until end else m >= startMin || m < end
        val toChange = if (inside) ((end - m) + 1440) % 1440 else ((startMin - m) + 1440) % 1440
        val fasted = if (inside) null else lastFoodMs?.let { (nowMs - it) / 60_000L }?.takeIf { it >= 0 }
        return State(inside, fasted, toChange.toLong(), startMin, end, (24 - hours) * 60L)
    }
}
