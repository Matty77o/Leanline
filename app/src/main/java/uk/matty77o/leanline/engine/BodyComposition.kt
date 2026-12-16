package uk.matty77o.leanline.engine

/**
 * Body-composition helpers. Without a DEXA scan or similar these are estimates, and the UI says so.
 */
object BodyComposition {
    const val FAT_KCAL_PER_KG = 9440.0      // Hall (2008): energy density of adipose-derived fat mass change
    const val LEAN_KCAL_PER_KG = 1816.0     // Hall (2008): energy density of lean mass change (mostly water + protein)
    const val FORBES_C = 10.4               // Forbes: dLean/dFat = 10.4 / FatMass

    fun bmi(weightKg: Double, heightCm: Double): Double = weightKg / ((heightCm / 100.0) * (heightCm / 100.0))

    /** Deurenberg et al. (1991) body-fat % from BMI, age and sex. A population estimate only. */
    fun deurenbergBodyFatPct(weightKg: Double, heightCm: Double, age: Int, sex: Sex): Double =
        (1.2 * bmi(weightKg, heightCm) + 0.23 * age - 10.8 * (if (sex == Sex.MALE) 1 else 0) - 5.4).coerceIn(3.0, 60.0)

    fun fatMassKg(b: Body): Double {
        val pct = b.bodyFatPct ?: deurenbergBodyFatPct(b.weightKg, b.heightCm, b.ageYears, b.sex)
        return b.weightKg * pct / 100.0
    }

    /** Share of a slow, tissue-level weight change that is fat (Forbes partition). */
    fun fatFractionOfLoss(fatKg: Double): Double = fatKg / (fatKg + FORBES_C)

    /** Energy (kcal) per kg of tissue change at this body-fat level. Falls as you get leaner, so it is never a fixed 7,700. */
    fun energyDensity(fatKg: Double): Double {
        val ff = fatFractionOfLoss(fatKg)
        return ff * FAT_KCAL_PER_KG + (1 - ff) * LEAN_KCAL_PER_KG
    }
}
