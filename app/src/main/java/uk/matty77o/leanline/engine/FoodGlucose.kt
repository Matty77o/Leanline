package uk.matty77o.leanline.engine

/**
 * What your CGM did the last few times you ate a particular food: the reading when you ate it and the highest
 * reading in the 2 hours after. For your information only; never treatment or insulin advice.
 */
object FoodGlucose {
    data class Time(val atMs: Long, val withOther: Boolean)
    data class Reading(val ms: Long, val mmol: Double)
    data class One(val atMs: Long, val before: Double, val peak: Double, val withOther: Boolean)
    data class Summary(val times: List<One>) {
        val count get() = times.size
        val avgBefore get() = times.map { it.before }.average()
        val avgPeak get() = times.map { it.peak }.average()
        val avgRise get() = times.map { it.peak - it.before }.average()
        val mixed get() = times.count { it.withOther }
    }

    private const val TWO_HOURS = 2 * 3_600_000L
    private const val NEAR = 20 * 60_000L

    /** Needs a reading within 20 minutes of eating and at least 4 readings in the 2 hours after. Newest first, up to [max]. */
    fun summarise(eaten: List<Time>, cgm: List<Reading>, max: Int = 5): Summary? {
        val sorted = cgm.sortedBy { it.ms }
        val out = eaten.sortedByDescending { it.atMs }.mapNotNull { t ->
            val before = sorted.filter { kotlin.math.abs(it.ms - t.atMs) <= NEAR }.minByOrNull { kotlin.math.abs(it.ms - t.atMs) } ?: return@mapNotNull null
            val after = sorted.filter { it.ms > t.atMs && it.ms <= t.atMs + TWO_HOURS }
            if (after.size < 4) return@mapNotNull null
            One(t.atMs, before.mmol, maxOf(before.mmol, after.maxOf { it.mmol }), t.withOther)
        }.take(max)
        return if (out.isEmpty()) null else Summary(out)
    }
}
