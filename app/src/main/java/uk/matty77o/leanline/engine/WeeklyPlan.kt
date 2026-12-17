package uk.matty77o.leanline.engine

/**
 * Redistributes a weekly calorie allowance across selected active days without changing the
 * seven-day total. Weekdays use ISO numbering: Monday=1 … Sunday=7.
 */
object WeeklyPlan {
    fun adjustment(activeDays: Set<Int>, activeDayBonusKcal: Double, dayOfWeek: Int): Double {
        val days = activeDays.filter { it in 1..7 }.toSet()
        if (days.isEmpty() || days.size >= 7 || activeDayBonusKcal <= 0.0 || !activeDayBonusKcal.isFinite()) return 0.0
        if (dayOfWeek !in 1..7) return 0.0
        return if (dayOfWeek in days) activeDayBonusKcal
        else -(activeDayBonusKcal * days.size / (7 - days.size))
    }
}
