package uk.matty77o.leanline.engine

import kotlin.math.abs

/**
 * Rolling allowance for the rest of the current Monday-Sunday week.
 * Positive balance means unused allowance; negative means an over-target amount.
 * The balance is never reset at a week boundary.
 */
object RollingNutritionPlan {
    data class Amounts(
        val kcal: Double = 0.0,
        val carbs: Double = 0.0,
        val protein: Double = 0.0,
        val fat: Double = 0.0,
        val fibre: Double = 0.0
    ) {
        operator fun plus(other: Amounts) = Amounts(
            kcal + other.kcal, carbs + other.carbs, protein + other.protein,
            fat + other.fat, fibre + other.fibre
        )
        operator fun minus(other: Amounts) = Amounts(
            kcal - other.kcal, carbs - other.carbs, protein - other.protein,
            fat - other.fat, fibre - other.fibre
        )
        fun finiteOrZero() = Amounts(
            kcal.takeIf { it.isFinite() } ?: 0.0,
            carbs.takeIf { it.isFinite() } ?: 0.0,
            protein.takeIf { it.isFinite() } ?: 0.0,
            fat.takeIf { it.isFinite() } ?: 0.0,
            fibre.takeIf { it.isFinite() } ?: 0.0
        )
    }

    /** Only complete, food-logged days should be supplied; unlogged days are not assumed to be zero intake. */
    fun outstandingBalance(dailyDifferences: List<Amounts>): Amounts =
        dailyDifferences.fold(Amounts()) { total, day -> total + day.finiteOrZero() }

    /**
     * Split the outstanding balance evenly over the days left in this week (including today).
     * Daily changes are bounded to 10% of baseline and targets cannot fall below 90% of baseline.
     * A remainder not absorbed this week stays outstanding for the next week.
     */
    fun dailyAdjustment(
        balance: Amounts,
        daysRemaining: Int,
        baseline: Amounts,
        maxDailyFraction: Double = 0.10,
        minimumFraction: Double = 0.90
    ): Amounts {
        if (daysRemaining !in 1..7) return Amounts()
        fun part(value: Double, base: Double): Double {
            if (!value.isFinite() || !base.isFinite() || base <= 0.0) return 0.0
            val requested = value / daysRemaining
            val lower = base * (minimumFraction - 1.0)
            val upper = base * maxDailyFraction
            return requested.coerceIn(lower, upper)
        }
        return Amounts(
            part(balance.kcal, baseline.kcal),
            part(balance.carbs, baseline.carbs),
            part(balance.protein, baseline.protein),
            part(balance.fat, baseline.fat),
            part(balance.fibre, baseline.fibre)
        )
    }

    /** Remaining amount after today's bounded share has been allocated. */
    fun remaining(balance: Amounts, appliedDailyAdjustment: Amounts, daysRemaining: Int): Amounts {
        if (daysRemaining !in 1..7) return balance
        return balance - Amounts(
            appliedDailyAdjustment.kcal * daysRemaining,
            appliedDailyAdjustment.carbs * daysRemaining,
            appliedDailyAdjustment.protein * daysRemaining,
            appliedDailyAdjustment.fat * daysRemaining,
            appliedDailyAdjustment.fibre * daysRemaining
        )
    }
}
