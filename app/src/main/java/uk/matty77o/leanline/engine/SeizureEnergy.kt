package uk.matty77o.leanline.engine

/**
 * Very rough extra energy used by the muscles in a convulsive (shaking) seizure. Nobody has a measured figure for this,
 * so it borrows the range for vigorous to near-maximal exercise (6 to 12 times resting) and is always shown as a range.
 * Short all-out effort runs mostly on carbohydrate, so 80 to 100% is counted as carbs and up to 20% as fat.
 * For information only: never added to the diary or calorie target, and never to be used for insulin doses.
 */
object SeizureEnergy {
    data class Range(val low: Double, val high: Double)
    data class Estimate(val kcal: Range, val carbsG: Range, val fatG: Range)

    const val EMERGENCY_SEC = 5 * 60
    /** Longer than this is a typing slip or an emergency, not something to put a calorie figure on. */
    const val MAX_SEC = 30 * 60

    /** Null unless it was convulsive, with a known duration and weight. */
    fun estimate(durationSec: Int?, convulsive: Boolean?, weightKg: Double?): Estimate? {
        if (convulsive != true || durationSec == null || durationSec !in 1..MAX_SEC || weightKg == null || weightKg <= 0) return null
        val kgHours = weightKg * durationSec / 3600.0
        // Above resting, so one MET comes off each end.
        val kcal = Range(5.0 * kgHours, 11.0 * kgHours)
        return Estimate(kcal, Range(kcal.low * 0.8 / 4.1, kcal.high / 4.1), Range(0.0, kcal.high * 0.2 / 9.4))
    }

    fun text(r: Range, unit: String): String {
        val lo = Math.round(r.low); val hi = Math.round(r.high)
        return when { hi < 1 -> "under 1 $unit"; lo == hi -> "about $hi $unit"; else -> "$lo–$hi $unit" }
    }

    /** Minutes and seconds boxes to seconds. Both empty means not known. */
    fun seconds(min: String, sec: String): Int? =
        if (min.isBlank() && sec.isBlank()) null else ((min.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0)).takeIf { it > 0 }

    fun duration(sec: Int?): String = when {
        sec == null -> "length not known"
        sec < 60 -> "$sec sec"
        sec % 60 == 0 -> "${sec / 60} min"
        else -> "${sec / 60} min ${sec % 60} sec"
    }

    data class Reading(val epochMs: Long, val mmol: Double)
    data class GlucoseAround(val before: Double?, val lowestBefore: Double?, val highestAfter: Double?)
    /** Last reading in the 15 minutes before, lowest in the 2 hours before, highest in the 2 hours after. */
    fun glucoseAround(atMs: Long, readings: List<Reading>): GlucoseAround {
        val prior = readings.filter { it.epochMs in (atMs - 2 * 3_600_000L)..atMs }
        return GlucoseAround(prior.filter { it.epochMs >= atMs - 15 * 60_000L }.maxByOrNull { it.epochMs }?.mmol,
            prior.minOfOrNull { it.mmol },
            readings.filter { it.epochMs > atMs && it.epochMs <= atMs + 2 * 3_600_000L }.maxOfOrNull { it.mmol })
    }
}
