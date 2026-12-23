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
    fun plan(rnd: Random, kg: Double, kcal: Double, stepKcal: ClosedFloatingPointRange<Double>, moves: List<Move> = NORMAL): List<Step> {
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

    /** The usual moves, and the gentle low-impact set used during C-section recovery. */
    val NORMAL = Move.entries.filter { !it.gentle }
    val GENTLE = Move.entries.filter { it.gentle }

    /** The lock: at least 10 kcal (up to 12), as two or three different moves. Gentle: a smaller target, gentle moves only. */
    fun forLock(rnd: Random, kg: Double, gentle: Boolean = false) =
        if (gentle) plan(rnd, kg, 5.0 + rnd.nextDouble(), 1.6..2.6, GENTLE) else plan(rnd, kg, 10.0 + rnd.nextDouble() * 2.0, 3.5..6.0)

    /** Moves with no jumping or hopping: after a big meal or a drink. */
    val NO_JUMP = listOf(Move.SQUATS, Move.LUNGES, Move.SKY_PUNCHES, Move.TOE_TOUCHES, Move.SIDE_LUNGES)

    /**
     * The lock fitted to today's log ([uk.matty77o.leanline.engine.MoveTailor]): gentle moves and a smaller target
     * when going gentle, no jumping after a big meal or a drink, and a bit more when over today's calories.
     */
    fun forLock(rnd: Random, kg: Double, gentle: Boolean, tailor: uk.matty77o.leanline.engine.MoveTailor.Plan): List<Step> {
        return when (tailor.level) {
            uk.matty77o.leanline.engine.MoveTailor.Level.GENTLE -> forLock(rnd, kg, gentle = true)
            uk.matty77o.leanline.engine.MoveTailor.Level.NO_JUMPING ->
                if (gentle) forLock(rnd, kg, gentle = true) else plan(rnd, kg, 10.0 + rnd.nextDouble() * 2.0, 3.5..6.0, NO_JUMP)
            uk.matty77o.leanline.engine.MoveTailor.Level.MORE ->
                if (gentle) forLock(rnd, kg, gentle = true) else plan(rnd, kg, (10.0 + rnd.nextDouble() * 2.0) * tailor.lockFactor, 3.5..6.0)
            else -> forLock(rnd, kg, gentle)
        }
    }

    /** "I need more calories": bigger chunks of about 1½–3 minutes each. */
    fun forEarning(rnd: Random, kg: Double, kcal: Double, quick: Boolean = false, gentle: Boolean = false) =
        plan(rnd, kg, kcal, 12.0..22.0, movesFor(quick, gentle))
    fun movesFor(quick: Boolean, gentle: Boolean) = if (gentle) GENTLE else if (quick) QUICK else NORMAL

    /** The hardest-working moves only, for burning the most in the least time. */
    val QUICK = Move.entries.filter { it.met >= 7.0 && !it.gentle }

    /** Roughly what you can burn in [minutes] of quick-burn moves (net of sitting still). */
    fun quickKcal(minutes: Int, kg: Double) = minutes * QUICK.map { (it.met - 1.0) * kg / 60.0 }.average()

    fun encode(steps: List<Step>) = steps.joinToString(";") { "${it.move.name}:${it.reps}" }
    fun decode(s: String?): List<Step> = s.orEmpty().split(';').mapNotNull { part ->
        val (m, r) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        runCatching { Step(Move.valueOf(m), r.toInt()) }.getOrNull()
    }
}
