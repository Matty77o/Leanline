package uk.matty77o.leanline.engine

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Finds the times you usually have a snack, separately for weekdays and weekends, from the last few weeks of
 * logging. A time only counts as a habit if it happened on at least half of those days (and at least 3 times).
 */
object SnackPattern {
    data class Snack(val epochDay: Long, val minuteOfDay: Int, val name: String, val kcal: Double)
    data class Habit(val weekend: Boolean, val minuteOfDay: Int, val days: Int, val outOf: Int, val usual: List<String>)

    const val WINDOW_DAYS = 28
    private const val SPAN = 45          // snacks within 45 minutes of each other count as the same habit

    fun isWeekend(day: Long) = LocalDate.ofEpochDay(day).dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }

    /**
     * @param snacks snack-time logs from the window
     * @param loggedDays days in the window you logged reasonably fully (so an unlogged day isn't a "no snack" day)
     */
    fun habits(snacks: List<Snack>, loggedDays: Set<Long>, today: Long): List<Habit> {
        val from = today - WINDOW_DAYS
        val days = loggedDays.filter { it in from until today }
        return listOf(false, true).flatMap { weekend ->
            val typeDays = days.filter { isWeekend(it) == weekend }.toSet()
            if (typeDays.size < 3) return@flatMap emptyList()
            val s = snacks.filter { it.epochDay in typeDays }.sortedBy { it.minuteOfDay }
            val found = mutableListOf<Habit>()
            val used = BooleanArray(s.size)
            // Grow each cluster from the busiest start point so the strongest habit wins.
            while (true) {
                var best: List<Int> = emptyList()
                for (i in s.indices) {
                    if (used[i]) continue
                    val group = s.indices.filter { j -> !used[j] && s[j].minuteOfDay in s[i].minuteOfDay..(s[i].minuteOfDay + SPAN) }
                    if (group.map { s[it].epochDay }.toSet().size > best.map { s[it].epochDay }.toSet().size) best = group
                }
                val dayCount = best.map { s[it].epochDay }.toSet().size
                if (dayCount < 3 || dayCount * 2 < typeDays.size) break
                best.forEach { used[it] = true }
                val minutes = best.map { s[it].minuteOfDay }.sorted()
                val usual = best.map { s[it].name }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(3)
                found += Habit(weekend, minutes[minutes.size / 2], dayCount, typeDays.size, usual)
                if (found.size >= 3) break
            }
            found
        }.sortedWith(compareBy({ it.weekend }, { it.minuteOfDay }))
    }

    /** Your own lighter snacks (150 kcal or less a go) you've had more than once, most frequent first. */
    fun lighterIdeas(snacks: List<Snack>, limit: Int = 3): List<String> = snacks.filter { it.kcal in 1.0..150.0 }
        .groupBy { it.name }.filterValues { it.size >= 2 }.entries
        .sortedByDescending { it.value.size }.map { (n, l) -> "$n (${l.map { it.kcal }.average().toInt()} kcal)" }.take(limit)

    /** The next nudge, [leadMinutes] before a habit, strictly after [nowMinute] today or on a later day. */
    fun nextNudge(habits: List<Habit>, today: Long, nowMinute: Int, leadMinutes: Int = 10): Pair<Long, Habit>? {
        for (d in 0..7) {
            val day = today + d
            val h = habits.filter { it.weekend == isWeekend(day) }
                .sortedBy { it.minuteOfDay }
                .firstOrNull { d > 0 || it.minuteOfDay - leadMinutes > nowMinute }
            if (h != null) return day to h
        }
        return null
    }
}
