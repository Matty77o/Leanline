package uk.matty77o.leanline.engine

import kotlin.math.min

/**
 * Redistributes a weekly calorie allowance across selected active days without changing the
 * seven-day total. Weekdays use ISO numbering: Monday=1 … Sunday=7.
 */
object WeeklyPlan {
    fun adjustment(
        activeDays: Set<Int>,
        activeDayBonusKcal: Double,
        dayOfWeek: Int,
        baselineKcal: Double = Double.POSITIVE_INFINITY,
        minimumRestDayKcal: Double = 0.0
    ): Double {
        val days = activeDays.filter { it in 1..7 }.toSet()
        if (days.isEmpty() || days.size >= 7 || activeDayBonusKcal <= 0.0 || !activeDayBonusKcal.isFinite()) return 0.0
        if (dayOfWeek !in 1..7) return 0.0
        val restDays = 7 - days.size
        val maxReduction = if (baselineKcal.isFinite()) (baselineKcal - minimumRestDayKcal).coerceAtLeast(0.0) else Double.POSITIVE_INFINITY
        val safeBonus = min(activeDayBonusKcal, maxReduction * restDays / days.size)
        if (safeBonus <= 0.0) return 0.0
        return if (dayOfWeek in days) safeBonus else -(safeBonus * days.size / restDays)
    }
}
