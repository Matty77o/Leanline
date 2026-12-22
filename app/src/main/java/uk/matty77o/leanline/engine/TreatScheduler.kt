package uk.matty77o.leanline.engine

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fits the foods someone wants this week into their week, so they can have them and still lose weight:
 * 1. Each day keeps enough for proper meals (never below a floor).
 * 2. Foods without a set day go on the day with the most room; repeats go on different days.
 * 3. A day that goes over is balanced with exercise they like, within safe limits (60 minutes a day, 5 hours a week), and/or by
 *    eating a little less on days with room (at most 20% of a day's budget each). They choose which comes first.
 * 5. Anything that still doesn't fit is reported honestly, with how much it slows the week down. Nothing is hidden.
 * Calories come from the person (or official menus); nothing is guessed.
 */
object TreatScheduler {
    data class Want(val name: String, val kcal: Double, val day: Int? = null, val times: Int = 1)
    data class Session(val type: ExerciseType, val minutes: Int, val kcal: Double)
    data class Day(val index: Int, val treats: List<Want>, val mealsKcal: Double, val exercise: Session?, val over: Double) {
        val treatKcal get() = treats.sumOf { it.kcal }
        val eaten get() = treatKcal + mealsKcal
    }
    data class Plan(val days: List<Day>, val budget: Double, val maintenance: Double, val exerciseMinutes: Int, val exerciseKcal: Double,
                    val notFitting: Double, val weeklyDeficit: Double) {
        /** Roughly, using 7,700 kcal per kg of body fat. */
        val kgThisWeek get() = weeklyDeficit / 7700.0
        val fits get() = notFitting < 1
    }

    const val MAX_MIN_DAY = 60
    const val MAX_MIN_WEEK = 300
    private const val BORROW_SHARE = 0.20

    /** The least a day keeps for proper meals besides the treats. */
    fun mealFloor(budget: Double) = max(600.0, budget * 0.45)

    fun plan(wants: List<Want>, budget: Double, maintenance: Double, weightKg: Double, likes: List<ExerciseType>, exerciseAllowed: Boolean = true,
             moveFirst: Boolean = true): Plan {
        require(budget > 0)
        val floor = mealFloor(budget)
        val treats = List(7) { mutableListOf<Want>() }
        // Each serving is placed separately: set days first, then the biggest flexible ones where there's most room.
        val singles = wants.flatMap { w -> List(w.times.coerceIn(1, 7)) { w.copy(times = 1) } }
        singles.filter { it.day != null }.forEach { treats[it.day!!.coerceIn(0, 6)] += it }
        singles.filter { it.day == null }.sortedByDescending { it.kcal }.forEach { w ->
            val sameDays = treats.indices.filter { d -> treats[d].any { it.name.equals(w.name, true) } }.toSet()
            val d = treats.indices.sortedWith(compareBy<Int>({ it in sameDays }, { treats[it].sumOf { t -> t.kcal } })).first()
            treats[d] += w
        }
        // Room after keeping proper meals (negative = over).
        val spare = DoubleArray(7) { budget - floor - treats[it].sumOf { t -> t.kcal } }
        val meals = DoubleArray(7) { max(floor, budget - treats[it].sumOf { t -> t.kcal }) }
        val lent = DoubleArray(7)
        val sessions = arrayOfNulls<Session>(7)
        val acts = likes.ifEmpty { listOf(ExerciseType.WALKING) }
        var weekMin = 0; var turn = 0
        fun borrow() {
            for (d in 0 until 7) {
                var need = -spare[d]
                if (need <= 0) continue
                for (o in (0 until 7).sortedByDescending { spare[it] }) {
                    if (need <= 0) break
                    if (o == d || spare[o] <= 0) continue
                    val give = min(min(spare[o], budget * BORROW_SHARE - lent[o]), need)
                    if (give <= 0) continue
                    spare[o] -= give; lent[o] += give; meals[o] -= give
                    need -= give; spare[d] += give
                }
            }
        }
        fun move() {
            if (!exerciseAllowed || weightKg <= 0) return
            for (d in (0 until 7).sortedBy { spare[it] }) {
                if (spare[d] >= 0 || weekMin >= MAX_MIN_WEEK || sessions[d] != null) continue
                val t = acts[turn++ % acts.size]
                val perMin = Energy.exerciseNetKcal(t.metMid, weightKg, 1.0)
                if (perMin <= 0) continue
                val wanted = ceil(-spare[d] / perMin / 5).toInt() * 5
                val minutes = minOf(wanted, MAX_MIN_DAY, MAX_MIN_WEEK - weekMin)
                if (minutes < 10) continue
                val kcal = Energy.exerciseNetKcal(t.metMid, weightKg, minutes.toDouble())
                sessions[d] = Session(t, minutes, kcal); weekMin += minutes
                spare[d] += kcal
            }
        }
        if (moveFirst) { move(); borrow() } else { borrow(); move() }
        val over = DoubleArray(7) { max(0.0, -spare[it]) }
        val days = (0 until 7).map { Day(it, treats[it], meals[it], sessions[it], over[it]) }
        val eaten = days.sumOf { it.eaten }
        val exKcal = days.sumOf { it.exercise?.kcal ?: 0.0 }
        return Plan(days, budget, maintenance, weekMin, exKcal, over.sum(), 7 * maintenance + exKcal - eaten)
    }

    /** Things to try when the week doesn't fit. */
    fun suggestions(p: Plan): List<String> = buildList {
        if (p.fits) return@buildList
        val biggest = p.days.flatMap { it.treats }.maxByOrNull { it.kcal }
        biggest?.let { add("Have ${it.name} next week instead, or share it (saves about ${(it.kcal / 2).roundToInt()} kcal).") }
        add("Pick a smaller size of one of the foods.")
        if (p.exerciseMinutes >= MAX_MIN_WEEK) add("You're already at 5 hours of exercise this week; more isn't planned, to keep it safe.")
        if (p.weeklyDeficit > 0) add("Even as it is, you'd still be about ${"%.1f".format(p.kgThisWeek)} kg down this week, just slower.")
    }
}
