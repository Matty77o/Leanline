package uk.matty77o.leanline.move

/**
 * The hourly "100 steps" rules, kept free of Android so they can be tested.
 *
 * - The day starts when you've walked [STEPS] steps since the first check of the morning, or at [DEADLINE_HOUR]
 *   anyway (and then the alarm goes off straight away).
 * - After that, every hour until [END_HOUR]: fewer than [STEPS] steps in the last hour → alarm.
 * - The phone's step counter counts from when it was last switched on, so a smaller number means a restart.
 */
object MovePlan {
    const val STEPS = 100
    const val FIRST_CHECK_HOUR = 5
    const val DEADLINE_HOUR = 10
    const val END_HOUR = 22
    const val MORNING_CHECK_MIN = 15
    const val HOUR_MIN = 60

    data class State(
        val day: Long = -1,
        val started: Boolean = false,
        val baseline: Long? = null,      // step counter at the first check of the day
        val lastTotal: Long? = null      // step counter at the last hourly check
    )

    enum class Action { NOTHING, ALARM }

    data class Decision(val state: State, val action: Action, val nextCheckInMinutes: Int?, val reason: String)

    /** [minuteOfDay] is local time; [total] is the phone's step counter now (null if it couldn't be read). */
    fun check(s0: State, today: Long, minuteOfDay: Int, total: Long?): Decision {
        var s = if (s0.day != today) State(day = today) else s0
        val hour = minuteOfDay / 60
        if (hour < FIRST_CHECK_HOUR) return Decision(s, Action.NOTHING, FIRST_CHECK_HOUR * 60 - minuteOfDay, "Too early")
        if (hour >= END_HOUR) return Decision(s, Action.NOTHING, (24 * 60 - minuteOfDay) + FIRST_CHECK_HOUR * 60, "Done for today")
        if (total == null) return Decision(s, Action.NOTHING, if (s.started) HOUR_MIN else MORNING_CHECK_MIN, "Couldn't read steps")
        // A restart resets the phone's counter: start counting again from here.
        fun since(ref: Long?) = if (ref == null || total < ref) 0L else total - ref

        if (!s.started) {
            if (s.baseline == null || total < s.baseline!!) s = s.copy(baseline = total)
            return when {
                since(s.baseline) >= STEPS ->
                    Decision(s.copy(started = true, lastTotal = total), Action.NOTHING, HOUR_MIN, "Up and about: hourly checks start now")
                hour >= DEADLINE_HOUR ->
                    Decision(s.copy(started = true, lastTotal = total), Action.ALARM, HOUR_MIN, "10am and no morning steps yet")
                else -> Decision(s, Action.NOTHING, MORNING_CHECK_MIN, "Waiting for your first 100 steps")
            }
        }
        val walked = since(s.lastTotal)
        val next = s.copy(lastTotal = total)
        return if (walked < STEPS) Decision(next, Action.ALARM, HOUR_MIN, "Only $walked steps in the last hour")
        else Decision(next, Action.NOTHING, HOUR_MIN, "$walked steps in the last hour")
    }
}


/**
 * What the hourly alarm asks for, so it isn't "100 steps" every single time. All are counted by the phone's step
 * counter, so there's nothing to fake and nothing to film.
 */
object MoveChallenges {
    data class Challenge(val title: String, val detail: String, val steps: Int)
    val ALL = listOf(
        Challenge("Walk 100 steps", "Anywhere you like: round the room, the hall, the garden.", 100),
        Challenge("Get a glass of water", "Walk to the kitchen, pour a glass, and walk it back. Drink it too.", 60),
        Challenge("Stairs up and down twice", "Use the handrail. If there are no stairs, walk 80 steps instead.", 80),
        Challenge("March on the spot", "Knees up, arms swinging, while you watch something. 150 steps.", 150),
        Challenge("Lap of the house", "Every room once, and open a window while you're at it.", 120),
        Challenge("Step outside", "Front door, a few houses down and back. Fresh air counts double (not really).", 200),
        Challenge("Tidy as you walk", "Put five things back where they belong. Every step counts.", 100),
        Challenge("Phone call on your feet", "Next call or voice note, pace while you talk. 120 steps.", 120),
        Challenge("Walk after your meal", "A slow, easy walk to help your meal go down. Round the house or down the road.", 200)
    )
    private const val WATER = 1
    private const val STAIRS = 2
    private const val MARCH = 3
    private const val OUTSIDE = 5
    private const val AFTER_MEAL = 8

    /** A different one from last time, chosen at random from the rest. */
    fun next(last: Int, rnd: kotlin.random.Random = kotlin.random.Random.Default): Int =
        ALL.indices.filter { it != last && it != AFTER_MEAL }.random(rnd)

    /**
     * Picks this hour's job to fit today's log ([uk.matty77o.leanline.engine.MoveTailor]) and scales its steps.
     * Returns the index (to remember for next time) and the challenge with its tailored step count.
     */
    fun pick(last: Int, plan: uk.matty77o.leanline.engine.MoveTailor.Plan,
             rnd: kotlin.random.Random = kotlin.random.Random.Default): Pair<Int, Challenge> {
        val gentle = plan.level == uk.matty77o.leanline.engine.MoveTailor.Level.GENTLE
        val preferred = when (plan.prefer) {
            uk.matty77o.leanline.engine.MoveTailor.Prefer.WATER -> WATER
            uk.matty77o.leanline.engine.MoveTailor.Prefer.WALK_AFTER_MEAL -> AFTER_MEAL
            else -> null
        }?.takeIf { it != last }
        val i = preferred ?: ALL.indices.filter { i ->
            i != last && i != AFTER_MEAL &&
                !(plan.prefer == uk.matty77o.leanline.engine.MoveTailor.Prefer.STAY_NEAR_LOO && i in setOf(STAIRS, OUTSIDE)) &&
                !(gentle && i in setOf(STAIRS, MARCH, OUTSIDE))
        }.random(rnd)
        val c = ALL[i]
        return i to c.copy(steps = uk.matty77o.leanline.engine.MoveTailor.steps(c.steps, plan))
    }
}
