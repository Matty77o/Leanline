package uk.matty77o.leanline.engine

/**
 * Spots hypo treatments in the diary: a high-sugar snack logged while glucose was low. Only labels and counts what
 * happened, for you and your diabetes team. It never suggests how much to eat or any insulin change.
 */
object HypoTreatment {
    const val LOW = 3.9
    const val HIGH = 10.0
    /** Sugar in one entry for it to count as a hypo treatment (glucose tablets, juice, sweets). */
    const val MIN_SUGAR_G = 10.0

    data class Food(val id: Long, val epochMs: Long, val meal: String, val name: String, val sugars: Double)
    data class Reading(val epochMs: Long, val mmol: Double)

    data class Treatment(val foodIds: List<Long>, val epochMs: Long, val day: Long, val lowMmol: Double, val sugarG: Double,
                         /** Another low within 2 hours of recovering. */ val repeated: Boolean,
                         /** Over 10.0 within 3 hours. */ val reboundHigh: Boolean, val peakAfter: Double?)

    data class Summary(val treatments: List<Treatment>, val days: Int) {
        val count get() = treatments.size
        val daysWithTreatment get() = treatments.map { it.day }.distinct().size
        val maxPerDay get() = treatments.groupBy { it.day }.values.maxOfOrNull { it.size } ?: 0
        val perDay get() = if (days > 0) count.toDouble() / days else 0.0
        val repeated get() = treatments.count { it.repeated }
        val rebounds get() = treatments.count { it.reboundHigh }
        val avgSugar get() = treatments.map { it.sugarG }.average().takeIf { !it.isNaN() }
        /** Hour of day (0–23) → treatments, for spotting a time of day they cluster. */
        val byHour get() = treatments.groupBy { java.time.Instant.ofEpochMilli(it.epochMs).atZone(uk.matty77o.leanline.data.Dates.zone).hour }.mapValues { it.value.size }
    }

    private const val MIN = 60_000L

    fun isSnack(meal: String) = meal.uppercase().startsWith("SNACK")

    /** Lowest reading from 20 minutes before to 5 minutes after the food was logged, if it was under 3.9. */
    private fun lowAt(readings: List<Reading>, t: Long): Double? =
        readings.filter { it.epochMs in (t - 20 * MIN)..(t + 5 * MIN) }.minOfOrNull { it.mmol }?.takeIf { it < LOW }

    /** Ids of diary entries that look like hypo treatments. */
    fun ids(foods: List<Food>, readings: List<Reading>): Set<Long> =
        foods.filter { isSnack(it.meal) && it.sugars >= MIN_SUGAR_G && lowAt(readings, it.epochMs) != null }.map { it.id }.toSet()

    fun summarise(foods: List<Food>, readings0: List<Reading>, days: Int, zone: java.time.ZoneId = uk.matty77o.leanline.data.Dates.zone): Summary {
        val readings = readings0.sortedBy { it.epochMs }
        val hits = foods.filter { isSnack(it.meal) && it.sugars >= MIN_SUGAR_G }.mapNotNull { f -> lowAt(readings, f.epochMs)?.let { f to it } }.sortedBy { it.first.epochMs }
        // Several items within 20 minutes (tablets then juice) are one treatment.
        val groups = mutableListOf<MutableList<Pair<Food, Double>>>()
        hits.forEach { h -> val last = groups.lastOrNull(); if (last != null && h.first.epochMs - last.last().first.epochMs <= 20 * MIN) last += h else groups += mutableListOf(h) }
        val out = groups.map { g ->
            val t = g.first().first.epochMs
            val after = readings.filter { it.epochMs in t..(t + 3 * 60 * MIN) }
            val recovered = after.firstOrNull { it.mmol >= LOW && it.epochMs > t }
            val repeated = recovered != null && readings.any { it.epochMs in (recovered.epochMs + 1)..(recovered.epochMs + 2 * 60 * MIN) && it.mmol < LOW }
            val peak = after.maxOfOrNull { it.mmol }
            Treatment(g.map { it.first.id }, t, java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate().toEpochDay(),
                g.minOf { it.second }, g.sumOf { it.first.sugars }, repeated, (peak ?: 0.0) > HIGH, peak)
        }
        return Summary(out, days)
    }
}
