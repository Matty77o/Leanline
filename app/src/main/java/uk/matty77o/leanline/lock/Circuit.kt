package uk.matty77o.leanline.lock

import kotlin.math.ceil
import kotlin.random.Random

/** A mixed workout: a few different moves in a random order, adding up to a calorie target. */
object Circuit {
    data class Step(val move: Move, val reps: Int) {
        fun kcal(kg: Double) = reps * move.kcalPerRep(kg)
    }

    /**
     * Splits [kcal] into steps of roughly [stepKcal] each, never the same move twice in a row and not repeating a
     * move until the others have had a turn. Always burns at least [kcal].
     */
    fun plan(rnd: Random, kg: Double, kcal: Double, stepKcal: ClosedFloatingPointRange<Double>, moves: List<Move> = Move.entries): List<Step> {
        val w = kg.coerceIn(40.0, 250.0)
        val out = mutableListOf<Step>()
        var bag = mutableListOf<Move>()
        var done = 0.0
        while (done < kcal - 0.01) {
            if (bag.isEmpty()) bag = moves.shuffled(rnd).toMutableList()
            val last = out.lastOrNull()?.move
            val move = bag.firstOrNull { it != last } ?: bag.first()
            bag.remove(move)
            val left = kcal - done
            var want = stepKcal.start + rnd.nextDouble() * (stepKcal.endInclusive - stepKcal.start)
            if (left - want < stepKcal.start * 0.6) want = left          // don't leave a tiny last step
            var reps = maxOf(4, ceil(minOf(want, left) / move.kcalPerRep(w)).toInt())
            if (move.paired && reps % 2 == 1) reps++
            out += Step(move, reps)
            done += reps * move.kcalPerRep(w)
        }
        return out
    }

    /** The lock: at least 10 kcal (up to 12), as two or three different moves. */
    fun forLock(rnd: Random, kg: Double) = plan(rnd, kg, 10.0 + rnd.nextDouble() * 2.0, 3.5..6.0)

    /** "I need more calories": bigger chunks of about 1½–3 minutes each. */
    fun forEarning(rnd: Random, kg: Double, kcal: Double, quick: Boolean = false) =
        plan(rnd, kg, kcal, 12.0..22.0, if (quick) QUICK else Move.entries)

    /** The hardest-working moves only, for burning the most in the least time. */
    val QUICK = Move.entries.filter { it.met >= 7.0 }

    /** Roughly what you can burn in [minutes] of quick-burn moves (net of sitting still). */
    fun quickKcal(minutes: Int, kg: Double) = minutes * QUICK.map { (it.met - 1.0) * kg / 60.0 }.average()

    fun encode(steps: List<Step>) = steps.joinToString(";") { "${it.move.name}:${it.reps}" }
    fun decode(s: String?): List<Step> = s.orEmpty().split(';').mapNotNull { part ->
        val (m, r) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        runCatching { Step(Move.valueOf(m), r.toInt()) }.getOrNull()
    }
}
