package uk.matty77o.leanline.engine

import java.util.Locale
import kotlin.math.roundToInt

/**
 * How much of a later-in-the-day weigh-in is food and drink still in your body (not fat), so the reading can be
 * compared fairly with first-thing-in-the-morning weigh-ins. Uses only what you logged today before weighing.
 */
object TemporaryWeight {
    /** Water lost by breathing and through the skin while awake, roughly 0.8 kg a day. */
    const val INSENSIBLE_G_PER_HOUR = 35.0
    /** Typical wee when the volume wasn't measured. */
    const val TYPICAL_URINE_ML = 250.0

    data class Result(
        val temporaryKg: Double,
        val morningEquivalentKg: Double,
        val lines: List<String>,
        val rough: Boolean
    )

    /**
     * @param foodG grams of food logged today before the weigh-in
     * @param drinksMl drinks logged today before the weigh-in
     * @param firstIntakeMinute time of the first food or drink today
     * @param urineMlMeasured total measured wee volume (null if any visit wasn't measured)
     * @param urineVisits number of wees logged
     * @param stoolG estimated from the sizes logged
     * @param sweatMl estimated sweat from workouts
     */
    fun estimate(readingKg: Double, weighMinute: Int, foodG: Double, drinksMl: Double, firstIntakeMinute: Int?,
                 urineMlMeasured: Double?, urineVisits: Int, stoolG: Double, sweatMl: Double): Result {
        val intake = foodG + drinksMl
        if (intake < 150 || firstIntakeMinute == null || weighMinute <= firstIntakeMinute)
            return Result(0.0, readingKg, listOf("Nothing much eaten or drunk before this weigh-in, so it's a clean reading."), false)
        val hours = (weighMinute - firstIntakeMinute) / 60.0
        val urine = urineMlMeasured ?: urineVisits * TYPICAL_URINE_ML
        val breath = hours * INSENSIBLE_G_PER_HOUR
        val inTransit = (intake - urine - stoolG - sweatMl - breath).coerceIn(0.0, intake)
        fun g(v: Double) = if (v >= 1000) String.format(Locale.UK, "%.1f kg", v / 1000) else "${v.roundToInt()} g"
        val lines = buildList {
            add("Food ${g(foodG)} and drinks ${g(drinksMl)} logged since ${"%02d:%02d".format(firstIntakeMinute / 60, firstIntakeMinute % 60)}")
            if (urine > 0) add("Minus wee: ${g(urine)}" + if (urineMlMeasured == null) " (${urineVisits} visit(s) at a typical 250 ml)" else " (measured)")
            if (stoolG > 0) add("Minus bowel movements: about ${g(stoolG)}")
            if (sweatMl > 0) add("Minus sweat from workouts: about ${g(sweatMl)}")
            add("Minus breathing and skin since then: about ${g(breath)}")
            add("Still in your body as food and drink: about ${g(inTransit)}. This isn't fat; it passes or is used up over the next day.")
        }
        val rough = urineMlMeasured == null && urineVisits == 0 && hours > 3
        return Result(inTransit / 1000.0, readingKg - inTransit / 1000.0,
            if (rough) lines + "No toilet visits logged since, so this is the upper end. Logging wees makes it more accurate." else lines, rough)
    }
}
