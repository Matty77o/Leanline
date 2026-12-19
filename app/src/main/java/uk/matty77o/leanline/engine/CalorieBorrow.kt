package uk.matty77o.leanline.engine

/**
 * "I need more calories": borrow some of tomorrow's allowance today. Today's target goes up by the amount and
 * tomorrow's goes down by the same, so the week still adds up.
 */
object CalorieBorrow {
    data class Borrow(val day: Long, val kcal: Double)

    /** Never borrow more than this in one day. */
    const val MAX_PER_DAY = 500.0

    /** What borrowing changes on [day]: plus what was borrowed that day, minus what the day before borrowed from it. */
    fun adjustment(day: Long, borrows: List<Borrow>): Double =
        borrows.filter { it.day == day }.sumOf { it.kcal } - borrows.filter { it.day + 1 == day }.sumOf { it.kcal }

    /**
     * Most you can borrow today: up to [MAX_PER_DAY] a day in total, and tomorrow (after paying back) mustn't drop under
     * your safe minimum. [tomorrowBaseKcal] is tomorrow's normal plan before borrowing.
     */
    fun maxToday(today: Long, borrows: List<Borrow>, tomorrowBaseKcal: Double, minimumKcal: Double): Double {
        val already = borrows.filter { it.day == today }.sumOf { it.kcal }
        val tomorrowRoom = tomorrowBaseKcal + borrows.filter { it.day == today + 1 }.sumOf { it.kcal } - already - minimumKcal
        return minOf(MAX_PER_DAY - already, tomorrowRoom).coerceAtLeast(0.0)
    }
}
