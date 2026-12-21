package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * Rough split of exercise energy into fat and carbohydrate used. The body burns a mix: more fat at an easy pace,
 * more carbohydrate (blood glucose and stored glycogen) as it gets harder (the "crossover" seen in exercise studies,
 * e.g. Romijn 1993, Achten & Jeukendrup 2004). Fat ≈ 9.4 kcal/g, carbohydrate ≈ 4.1 kcal/g.
 * This is fuel used during the exercise, not body fat lost: that depends on the whole day's balance.
 */
object FuelBurn {
    fun fatShare(i: Intensity?): Double = when (i) {
        Intensity.LOW -> 0.55
        Intensity.VIGOROUS -> 0.20
        else -> 0.40
    }
    /** Steps are mostly easy walking. */
    const val STEPS_FAT_SHARE = 0.55

    fun fatG(kcal: Double, share: Double) = kcal * share / 9.4
    fun carbG(kcal: Double, share: Double) = kcal * (1 - share) / 4.1

    /** Grams of the focus fuel, or null when the focus isn't fat, saturates, carbs or sugar (then calories are shown). */
    fun grams(focus: TodayRings.Metric?, kcal: Double, share: Double): Double? = when (focus) {
        TodayRings.Metric.FAT, TodayRings.Metric.SAT_FAT -> fatG(kcal, share)
        TodayRings.Metric.CARBS, TodayRings.Metric.SUGARS -> carbG(kcal, share)
        else -> null
    }
    /** "fat", "carbs" or "sugar", for labels. Saturates show as fat: the body burns fat, not one type of it. */
    fun word(focus: TodayRings.Metric?): String? = when (focus) {
        TodayRings.Metric.FAT, TodayRings.Metric.SAT_FAT -> "fat"
        TodayRings.Metric.CARBS -> "carbs"
        TodayRings.Metric.SUGARS -> "sugar"
        else -> null
    }
    /** Lemy's rep circuits are a mix of moves: treated as moderate effort overall. */
    val CIRCUIT_SHARE = fatShare(Intensity.MODERATE)

    /** Exercise calories (above resting) that use about [grams] of fat or carbohydrate as fuel. */
    fun kcalFor(focus: TodayRings.Metric?, grams: Double, share: Double): Double? = when (word(focus)) {
        "fat" -> grams * 9.4 / share
        "sugar", "carbs" -> grams * 4.1 / (1 - share)
        else -> null
    }

    /** "≈12 g sugar", or null to show calories instead. */
    fun text(focus: TodayRings.Metric?, kcal: Double, share: Double): String? {
        val g = grams(focus, kcal, share) ?: return null
        return "≈" + (if (g < 10) String.format(Locale.UK, "%.1f", g) else String.format(Locale.UK, "%,.0f", g)) + " g " + word(focus)
    }
    /** "≈12 g sugar (90 kcal)" when the big ring is fat, carbs or sugar, otherwise "90 kcal". */
    fun label(focus: TodayRings.Metric?, kcal: Double, share: Double = CIRCUIT_SHARE): String {
        val k = String.format(Locale.UK, "%,.0f kcal", kcal)
        return text(focus, kcal, share)?.let { "$it ($k)" } ?: k
    }

    fun note(focus: TodayRings.Metric?): String? = when (word(focus)) {
        "fat" -> "Fat burnt is an estimate of the fat used as fuel while moving (more at an easy pace). Losing body fat still depends on the whole day's calories."
        "sugar" -> "Sugar burnt is an estimate of the glucose and stored glycogen used as fuel while moving (more when it's harder). It's the same fuel as the carbs and sugar you eat."
        "carbs" -> "Carbs burnt is an estimate of the glucose and stored glycogen used as fuel while moving (more when it's harder)."
        else -> null
    }
}
