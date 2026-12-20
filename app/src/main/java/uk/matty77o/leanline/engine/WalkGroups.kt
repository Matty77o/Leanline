package uk.matty77o.leanline.engine

/**
 * A walk from Google Fit / Health Connect and Leanline's own GPS walks often cover the same time. The GPS walks are
 * folded into the walk they sit inside, so the Move tab shows one walk, and that walk's page shows the GPS details.
 */
object WalkGroups {
    data class W(val id: Long, val day: Long, val startMin: Int, val minutes: Double, val gps: Boolean, val stepBased: Boolean)

    /** Parent walk id → the GPS walks inside it (by start time). A GPS walk inside no other walk stays on its own. */
    fun group(all: List<W>, slackMin: Int = 5): Map<Long, List<Long>> {
        val parents = all.filter { !it.gps && it.stepBased && it.minutes > 0 }
        val out = linkedMapOf<Long, MutableList<Long>>()
        all.filter { it.gps }.sortedBy { it.startMin }.forEach { g ->
            val gEnd = g.startMin + g.minutes
            val p = parents.filter { p -> p.day == g.day && g.startMin >= p.startMin - slackMin && gEnd <= p.startMin + p.minutes + slackMin }
                .minByOrNull { it.minutes } ?: return@forEach
            out.getOrPut(p.id) { mutableListOf() }.add(g.id)
        }
        return out
    }

    fun hidden(groups: Map<Long, List<Long>>): Set<Long> = groups.values.flatten().toSet()
}
