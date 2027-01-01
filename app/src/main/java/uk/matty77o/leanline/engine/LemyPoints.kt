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
    /** LemyPoints is for proven healthy meals: nothing over this per portion is shared or shown as a LemyPoints meal. */
    const val MAX_PER_PORTION = 8.0
    fun qualifies(perPortion: Nutrients) = of(perPortion) <= MAX_PER_PORTION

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
