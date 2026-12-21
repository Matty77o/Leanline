package uk.matty77o.leanline.lock

/**
 * How hard you're going on a rep exercise, from your pace. Each move has a typical time per rep; going faster than
 * that is harder work and burns more per rep, slower burns less. The effect is capped (×0.75 to ×1.35) so a few
 * rushed reps can't inflate the total, and long pauses don't count as time spent working.
 */
class RepPace(val move: Move) {
    enum class Level(val label: String) { EASY("Easy pace"), STEADY("Steady"), HARD("Hard"), FLAT_OUT("Flat out") }

    private var last = 0L
    private val recent = ArrayDeque<Double>()
    var kcal = 0.0; private set
    var seconds = 0.0; private set
    var reps = 0; private set
    var factor = 1.0; private set
    val level get() = when { factor < 0.9 -> Level.EASY; factor < 1.1 -> Level.STEADY; factor < 1.25 -> Level.HARD; else -> Level.FLAT_OUT }

    /** A counted rep at [nowMs]. Returns the calories it was worth. */
    fun rep(nowMs: Long, kg: Double): Double {
        val nominal = move.repSeconds
        val gap = if (last == 0L) nominal else ((nowMs - last) / 1000.0)
        last = nowMs
        // Over three times the usual time is a rest: count the usual time, not the pause.
        val worked = if (gap > nominal * 3) nominal else gap.coerceAtLeast(nominal * 0.4)
        recent.addLast(worked); while (recent.size > 3) recent.removeFirst()
        factor = (nominal / recent.average()).coerceIn(0.75, 1.35)
        val k = move.kcalPerRep(kg) * factor
        kcal += k; seconds += worked; reps++
        return k
    }
}
