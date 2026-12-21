package uk.matty77o.leanline.engine

/**
 * Adult BMI with the NHS bands. For people from a South Asian, Chinese, other Asian, Middle Eastern, Black African or
 * African-Caribbean background the NHS and NICE (NG246) use lower cut-offs: overweight from 23, obesity from 27.5.
 * Not used for under-18s (they need age and sex centiles) or in pregnancy.
 */
object Bmi {
    enum class Band(val label: String) { UNDER("Underweight"), HEALTHY("Healthy weight"), OVER("Overweight"), OBESE("Obese"), SEVERE("Severely obese") }

    fun of(kg: Double, cm: Double): Double = kg / ((cm / 100.0) * (cm / 100.0))

    fun overFrom(lower: Boolean) = if (lower) 23.0 else 25.0
    fun obeseFrom(lower: Boolean) = if (lower) 27.5 else 30.0

    fun band(bmi: Double, lower: Boolean): Band = when {
        bmi < 18.5 -> Band.UNDER
        bmi < overFrom(lower) -> Band.HEALTHY
        bmi < obeseFrom(lower) -> Band.OVER
        !lower && bmi >= 40.0 -> Band.SEVERE
        else -> Band.OBESE
    }

    /** Weights (kg) that give a healthy BMI at this height. */
    fun healthyKg(cm: Double, lower: Boolean): ClosedFloatingPointRange<Double> {
        val m2 = (cm / 100.0) * (cm / 100.0)
        return 18.5 * m2..(overFrom(lower) - 0.1) * m2
    }

    /** Band edges for drawing the scale (start of each band), in BMI. */
    fun edges(lower: Boolean): List<Pair<Band, Double>> = buildList {
        add(Band.UNDER to 0.0); add(Band.HEALTHY to 18.5); add(Band.OVER to overFrom(lower)); add(Band.OBESE to obeseFrom(lower))
        if (!lower) add(Band.SEVERE to 40.0)
    }
}
