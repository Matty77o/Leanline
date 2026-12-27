package uk.matty77o.leanline.widget

import uk.matty77o.leanline.lemy.Mood
import java.util.Locale

/** Pure presentation maths for the launcher widget. */
object WidgetMetrics {
    /** Percentage of the journey from a higher starting weight down to a lower target. */
    fun progress(startKg: Double?, targetKg: Double, currentKg: Double?): Int {
        if (startKg == null || currentKg == null || !startKg.isFinite() ||
            !targetKg.isFinite() || !currentKg.isFinite() || startKg <= targetKg) return 0
        return (((startKg - currentKg) / (startKg - targetKg)) * 100.0)
            .toInt().coerceIn(0, 100)
    }

    data class State(val eaten: Double, val target: Double, val protein: Double, val proteinTarget: Double,
                     val waterMl: Int, val waterTarget: Int, val steps: Int?, val minute: Int,
                     val focusLabel: String = "kcal", val focusValue: Double? = null, val focusTarget: Double? = null, val focusIsLimit: Boolean = true)

    /** The ring's number and label: calories left by default, or whatever's in the big ring on Today. */
    fun ringValue(s: State): Pair<Double, Double> = if (s.focusValue != null && (s.focusTarget ?: 0.0) > 0) s.focusValue to s.focusTarget!! else s.eaten to s.target
    fun ringText(s: State): Pair<String, String> {
        val (v, t) = ringValue(s)
        if (t <= 0) return "–" to "kcal left"
        val unit = if (s.focusValue != null) "g ${s.focusLabel.lowercase()}" else "kcal"
        return if (!s.focusIsLimit && s.focusValue != null) String.format(Locale.UK, "%,.0f", v) to "of ${String.format(Locale.UK, "%,.0f", t)} $unit"
        else String.format(Locale.UK, "%,.0f", kotlin.math.abs(t - v)) to (if (v > t) "$unit over" else "$unit left")
    }

    fun fraction(s: State): Float = ringValue(s).let { (v, t) -> if (t <= 0) 0f else (v / t).toFloat().coerceIn(0f, 1f) }

    /** Sleepy late at night, worried when over, proud when on track in the evening, otherwise happy. */
    fun mood(s: State): Mood = when {
        s.minute >= 22 * 60 || s.minute < 5 * 60 -> Mood.SLEEPY
        ringValue(s).let { (v, t) -> s.focusIsLimit && t > 0 && v > t * 1.05 } -> Mood.WORRIED
        s.minute >= 17 * 60 && s.target > 0 && s.eaten in s.target * 0.6..s.target * 1.05 -> Mood.PROUD
        else -> Mood.HAPPY
    }

    fun line(s: State): String {
        val left = s.target - s.eaten
        return when {
            s.target <= 0 -> "Open Leanline to set up your day."
            s.eaten < 1 && s.minute < 11 * 60 -> "Morning! Breakfast with some protein is a great start."
            left < -50 -> "A bit over today. A walk helps, and tomorrow's a fresh start."
            s.minute >= 22 * 60 -> "Kitchen's closed. Time to wind down."
            s.proteinTarget > 0 && s.protein < s.proteinTarget * 0.5 && s.minute >= 15 * 60 -> "Protein's low so far. Something with protein for tea?"
            s.waterTarget > 0 && s.waterMl < s.waterTarget * 0.4 && s.minute >= 13 * 60 -> "Have a drink. You're behind on water."
            left in 0.0..250.0 -> "Nearly there. A light snack at most."
            else -> String.format(Locale.UK, "%,.0f kcal to play with. You've got this.", left)
        }
    }

    data class Stat(val label: String, val short: String, val long: String, val fraction: Float)

    /** Protein, drinks and steps for the widget's bars. */
    fun statItems(s: State, stepGoal: Int = 10_000): List<Stat> {
        fun frac(v: Double, t: Double) = if (t <= 0) 0f else (v / t).toFloat().coerceIn(0f, 1f)
        val p = Stat("protein", if (s.proteinTarget > 0) String.format(Locale.UK, "%.0f/%.0fg", s.protein, s.proteinTarget) else String.format(Locale.UK, "%.0fg", s.protein),
            if (s.proteinTarget > 0) String.format(Locale.UK, "%.0f / %.0f g", s.protein, s.proteinTarget) else String.format(Locale.UK, "%.0f g", s.protein), frac(s.protein, s.proteinTarget))
        val w = Stat("drinks", "${uk.matty77o.leanline.engine.Fluid.litres(s.waterMl)}/${uk.matty77o.leanline.engine.Fluid.litres(s.waterTarget)}L",
            "${uk.matty77o.leanline.engine.Fluid.litres(s.waterMl)} / ${uk.matty77o.leanline.engine.Fluid.litres(s.waterTarget)} L", frac(s.waterMl.toDouble(), s.waterTarget.toDouble()))
        val st = s.steps?.let { Stat("steps", String.format(Locale.UK, "%,d", it), String.format(Locale.UK, "%,d / %,d", it, stepGoal), frac(it.toDouble(), stepGoal.toDouble())) }
            ?: Stat("steps", "–", "–", 0f)
        return listOf(p, w, st)
    }

    fun stats(s: State): String {
        val p = if (s.proteinTarget > 0) String.format(Locale.UK, "Protein %.0f/%.0f g", s.protein, s.proteinTarget) else String.format(Locale.UK, "Protein %.0f g", s.protein)
        val w = "Drinks ${uk.matty77o.leanline.engine.Fluid.litres(s.waterMl)}/${uk.matty77o.leanline.engine.Fluid.litres(s.waterTarget)} L"
        val st = s.steps?.let { String.format(Locale.UK, "%,d steps", it) } ?: "Steps –"
        return "$p · $w · $st"
    }
}
