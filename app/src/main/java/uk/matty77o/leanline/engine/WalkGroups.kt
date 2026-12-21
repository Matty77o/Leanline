package uk.matty77o.leanline.engine

/**
 * The same walk often arrives several times: Google Fit's whole walk, Samsung Health's pieces of it and Leanline's own
 * GPS stretches. Walks that overlap in time (or follow on within a couple of minutes) are one outing: the diary and
 * Move tab show one entry, and its page lists the other recordings. The main entry is the longest walk from a health
 * app; a GPS walk leads only when no health app recorded the outing.
 */
object WalkGroups {
    data class W(val id: Long, val day: Long, val startMin: Int, val minutes: Double, val gps: Boolean, val stepBased: Boolean) {
        val end get() = startMin + minutes
    }

    /** Main walk id → the other recordings of the same outing (by start time). Walks with nothing overlapping aren't listed. */
    fun group(all: List<W>, slackMin: Int = 2): Map<Long, List<Long>> {
        val out = linkedMapOf<Long, List<Long>>()
        all.filter { (it.stepBased || it.gps) && it.minutes > 0 }.groupBy { it.day }.values.forEach { day ->
            val sorted = day.sortedWith(compareBy({ it.startMin }, { -it.minutes }))
            val clusters = mutableListOf<MutableList<W>>()
            var end = Double.NEGATIVE_INFINITY
            sorted.forEach { w ->
                if (clusters.isEmpty() || w.startMin > end + slackMin) { clusters += mutableListOf(w); end = w.end }
                else { clusters.last() += w; end = maxOf(end, w.end) }
            }
            clusters.filter { it.size > 1 }.forEach { c ->
                val main = c.filter { !it.gps }.maxByOrNull { it.minutes } ?: c.maxBy { it.minutes }
                out[main.id] = c.filter { it.id != main.id }.sortedBy { it.startMin }.map { it.id }
            }
        }
        return out
    }

    fun hidden(groups: Map<Long, List<Long>>): Set<Long> = groups.values.flatten().toSet()
}
