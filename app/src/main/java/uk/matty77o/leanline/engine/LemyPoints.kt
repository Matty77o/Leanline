package uk.matty77o.leanline.engine

import kotlin.math.roundToInt

/**
 * LemyPoints: one number for how filling-for-the-calories a food is. Lower is better.
 *
 * Energy is the base (1 point per 33 kcal). Saturated fat, sugars and salt add points; protein and fibre, which keep you
 * fuller, take some off. The take-off is capped so nothing with real calories ever scores zero (a protein shake still
 * counts). It's Lemy's own formula, worked out from the nutrition on the label or UK food data; nothing is guessed.
 *
 * The aim is a low-points day *within your calories*: points never go below your safe minimum calories, and a day
 * under it isn't a win (see [dayVerdict]).
 */
object LemyPoints {
    const val KCAL_PER_POINT = 33.0
    /**
     * What makes a LemyPoints meal, by meal: a calorie ceiling for a portion (snacks small, lunches medium, dinners a bit
     * more but not huge) and a ceiling on points per 100 kcal (how healthy the calories are). Snacks get a little more
     * room per 100 kcal because they're small and often fruit, whose natural sugar counts as sugar on labels.
     */
    data class Limit(val maxKcal: Double, val maxPer100Kcal: Double)
    val LIMITS = mapOf(
        "snack" to Limit(200.0, 4.5),
        "breakfast" to Limit(400.0, 3.3),
        "lunch" to Limit(550.0, 3.3),
        "dinner" to Limit(700.0, 3.3),
    )
    fun limitFor(meal: String) = LIMITS[meal.lowercase()] ?: LIMITS.getValue("dinner")

    /** Points per 100 kcal: lower means healthier calories. */
    fun per100Kcal(n: Nutrients) = if (n.kcal <= 0) 0.0 else of(n) / n.kcal * 100

    /** Whether a portion is a LemyPoints meal for [meal] ("snack", "breakfast", "lunch" or "dinner"). */
    fun qualifies(perPortion: Nutrients, meal: String): Boolean {
        val l = limitFor(meal)
        return perPortion.kcal in 1.0..l.maxKcal && per100Kcal(perPortion) <= l.maxPer100Kcal
    }

    /** Why a portion isn't a LemyPoints meal for [meal], in plain words (null if it is). */
    fun whyNot(perPortion: Nutrients, meal: String): String? {
        val l = limitFor(meal)
        val m = when (meal.lowercase()) { "snack" -> "snacks"; "lunch" -> "lunches"; "breakfast" -> "breakfasts"; else -> "dinners" }
        return when {
            perPortion.kcal > l.maxKcal -> "LemyPoints $m are up to ${l.maxKcal.toInt()} kcal a portion, and this is ${perPortion.kcal.toInt()}."
            per100Kcal(perPortion) > l.maxPer100Kcal -> "This comes to ${"%.1f".format(java.util.Locale.UK, per100Kcal(perPortion))} LemyPoints per 100 kcal; " +
                "LemyPoints $m are up to ${l.maxPer100Kcal} (less saturated fat, sugar and salt, or more protein and fibre, brings it down)."
            else -> null
        }
    }

    /** One line for the rules. */
    const val RULES = "Snacks up to 200 kcal, breakfasts up to 400, lunches up to 550 and dinners up to 700, with no more than 3.3 LemyPoints per 100 kcal (4.5 for snacks)."

    data class Breakdown(val energy: Double, val satFat: Double, val sugars: Double, val salt: Double, val protein: Double, val fibre: Double) {
        val total: Double get() = (energy + satFat + sugars + salt - protein - fibre).coerceAtLeast(0.0)
    }

    fun breakdown(n: Nutrients): Breakdown {
        val energy = n.kcal.coerceAtLeast(0.0) / KCAL_PER_POINT
        val protein = (n.protein.coerceAtLeast(0.0) / 10.0).coerceAtMost(energy * 0.5)
        val fibre = (n.fibre.coerceAtLeast(0.0) / 5.0).coerceAtMost(energy * 0.3)
        return Breakdown(energy, n.satFat.coerceAtLeast(0.0) / 3.0, n.sugars.coerceAtLeast(0.0) / 7.0, n.salt.coerceAtLeast(0.0) / 1.5, protein, fibre)
    }

    /** Points for this much food (exact; round only for showing). */
    fun of(n: Nutrients): Double = breakdown(n).total

    /** Whole points for showing: 0.5 and up rounds up, anything with calories is at least 1. */
    fun shown(p: Double, kcal: Double = 1.0): Int = if (kcal >= 10) maxOf(1, p.roundToInt()) else p.roundToInt()

    fun label(p: Double, kcal: Double = 1.0) = "${shown(p, kcal)} LP"

    /** A rough guide for a day: your calorie target in points, if every calorie scored average. Lower than this is good. */
    fun dayGuide(targetKcal: Double) = targetKcal / KCAL_PER_POINT * 1.15

    enum class Verdict { EAT_ENOUGH, GREAT, GOOD, HIGH }

    /**
     * How the day went. Under your safe minimum calories it's never a win: eat enough first. Otherwise lower points for
     * your calories is better (points per 100 kcal).
     */
    fun dayVerdict(points: Double, kcal: Double, safeMinKcal: Double): Verdict = when {
        kcal < safeMinKcal -> Verdict.EAT_ENOUGH
        kcal <= 0 -> Verdict.EAT_ENOUGH
        points / kcal * 100 <= 3.0 -> Verdict.GREAT
        points / kcal * 100 <= 3.8 -> Verdict.GOOD
        else -> Verdict.HIGH
    }

    /** Which part adds most, for a one-line tip. */
    fun biggestExtra(b: Breakdown): String? = listOf("saturated fat" to b.satFat, "sugar" to b.sugars, "salt" to b.salt)
        .filter { it.second >= 1.0 }.maxByOrNull { it.second }?.first
}
