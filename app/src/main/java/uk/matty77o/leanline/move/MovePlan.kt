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
