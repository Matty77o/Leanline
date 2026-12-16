package uk.matty77o.leanline.engine

import kotlin.math.max

enum class Meal(val label: String, val defaultShare: Double) {
    BREAKFAST("Breakfast", 0.25), LUNCH("Lunch", 0.35), DINNER("Dinner", 0.30), SNACKS("Snacks", 0.10)
}

data class MacroSet(val kcal: Double, val protein: Double, val fat: Double, val carbs: Double, val sugars: Double) {
    operator fun plus(o: MacroSet) = MacroSet(kcal + o.kcal, protein + o.protein, fat + o.fat, carbs + o.carbs, sugars + o.sugars)
    operator fun minus(o: MacroSet) = MacroSet(kcal - o.kcal, protein - o.protein, fat - o.fat, carbs - o.carbs, sugars - o.sugars)
    fun scale(f: Double) = MacroSet(kcal * f, protein * f, fat * f, carbs * f, sugars * f)
    fun floorZero() = MacroSet(max(0.0, kcal), max(0.0, protein), max(0.0, fat), max(0.0, carbs), max(0.0, sugars))

    companion object {
        val ZERO = MacroSet(0.0, 0.0, 0.0, 0.0, 0.0)
        fun of(t: Targets) = MacroSet(t.kcal, t.protein, t.fat, t.carbs, t.sugars)
        fun of(n: Nutrients) = MacroSet(n.kcal, n.protein, n.fat, n.carbs, n.sugars)
    }
}

data class MealBudget(val meal: Meal, val planned: MacroSet, val adjusted: MacroSet, val eaten: MacroSet) {
    val remaining get() = adjusted - eaten
}

object MealPlanner {
    fun normalise(shares: Map<Meal, Double>): Map<Meal, Double> {
        val total = Meal.entries.sumOf { shares[it] ?: 0.0 }.takeIf { it > 0 } ?: 1.0
        return Meal.entries.associateWith { (shares[it] ?: 0.0) / total }
    }

    /**
     * Adaptive allocation. A main meal that already has food logged is "done": its budget becomes what was eaten.
     * Whatever is left of the day (possibly less, if a meal ran over) is spread across the meals still to come,
     * in their usual proportions. Snacks stay open all day. Adjusted budgets always sum to the daily target
     * unless the day is already over target, in which case open meals get zero rather than negative budgets.
     */
    fun allocate(daily: MacroSet, shares: Map<Meal, Double>, eaten: Map<Meal, MacroSet>): List<MealBudget> {
        val s = normalise(shares)
        val done = Meal.entries.filter { it != Meal.SNACKS && (eaten[it]?.kcal ?: 0.0) > 0.0 }.toSet()
        val open = Meal.entries.filter { it !in done }
        val eatenDone = done.fold(MacroSet.ZERO) { a, m -> a + (eaten[m] ?: MacroSet.ZERO) }
        val eatenSnacks = eaten[Meal.SNACKS] ?: MacroSet.ZERO
        val pool = (daily - eatenDone - eatenSnacks).floorZero()
        val openShare = open.sumOf { s[it]!! }.takeIf { it > 0 } ?: 1.0
        return Meal.entries.map { m ->
            val planned = daily.scale(s[m]!!)
            val e = eaten[m] ?: MacroSet.ZERO
            val adjusted = when {
                m in done -> e
                m == Meal.SNACKS -> eatenSnacks + pool.scale(s[m]!! / openShare)
                else -> pool.scale(s[m]!! / openShare)
            }
            MealBudget(m, planned, adjusted, e)
        }
    }
}
