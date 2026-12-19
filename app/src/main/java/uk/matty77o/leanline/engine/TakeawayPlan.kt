package uk.matty77o.leanline.engine

/**
 * A planned takeaway night: extra calories on the night, paid for in small amounts on the days before it
 * (up to 6 days, from when you planned it). Each day's reduction is capped so no day drops too far.
 */
object TakeawayPlan {
    data class Plan(val day: Long, val extraKcal: Double, val createdDay: Long)

    /** Most a single day is reduced by: 15% of a normal day's budget. */
    const val MAX_DAILY_FRACTION = 0.15

    fun saveFrom(p: Plan) = maxOf(p.createdDay, p.day - 6)

    /** Calorie change for [day] from all plans: + on the night, − on the build-up days. */
    fun adjustment(day: Long, plans: List<Plan>, baseKcal: Double): Double = plans.sumOf { p ->
        when {
            day == p.day -> p.extraKcal
            day >= saveFrom(p) && day < p.day -> -perDaySaving(p, baseKcal)
            else -> 0.0
        }
    }

    fun perDaySaving(p: Plan, baseKcal: Double): Double {
        val days = (p.day - saveFrom(p)).toInt()
        if (days <= 0) return 0.0
        return minOf(p.extraKcal / days, baseKcal * MAX_DAILY_FRACTION)
    }

    /** How much of the extra is covered by the days before (the rest just comes out of the weekly balance). */
    fun covered(p: Plan, baseKcal: Double) = perDaySaving(p, baseKcal) * (p.day - saveFrom(p))
}
