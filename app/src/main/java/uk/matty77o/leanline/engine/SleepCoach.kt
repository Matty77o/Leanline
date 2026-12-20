package uk.matty77o.leanline.engine

/**
 * Sleep coach: from your usual bed and wake times to your goal ones, bringing both 15 minutes earlier each night.
 * Times are minutes on a "night clock" that runs past midnight (01:30 = 25:30 = 1530) so bedtimes after
 * midnight still compare properly. If last night slipped by more than 30 minutes, tonight holds instead of moving.
 */
object SleepCoach {
    const val STEP = 15
    const val SLIP = 30

    data class Plan(
        val startBed: Int, val startWake: Int,     // where you began (night clock)
        val goalBed: Int, val goalWake: Int,       // where you're heading
        val bed: Int, val wake: Int,               // tonight's bedtime and tomorrow's wake-up
        val lastStepDay: Long                      // the evening the plan last moved (or was set)
    ) {
        val reachedGoal get() = bed <= goalBed && wake <= goalWake
        val nightsToGo get() = maxOf((bed - goalBed + STEP - 1) / STEP, (wake - goalWake + STEP - 1) / STEP).coerceAtLeast(0)
    }

    /** Bedtimes before noon are after midnight: 01:30 → 25:30. Wake times stay as they are. */
    fun bedClock(minuteOfDay: Int) = if (minuteOfDay < 12 * 60) minuteOfDay + 1440 else minuteOfDay
    fun clock(nightMinute: Int) = ((nightMinute % 1440) + 1440) % 1440

    fun start(usualBed: Int, usualWake: Int, goalBed: Int, goalWake: Int, today: Long) =
        Plan(bedClock(usualBed), usualWake, bedClock(goalBed), goalWake, bedClock(usualBed), usualWake, today)

    /**
     * Moves the plan on for [today]'s evening: both times 15 minutes earlier (never past the goal), unless
     * [lastNightBed] (night clock, when you actually went to sleep, if known) was more than 30 minutes late.
     */
    fun advance(p: Plan, today: Long, lastNightBed: Int?): Plan {
        if (today <= p.lastStepDay) return p
        val slipped = lastNightBed != null && lastNightBed > p.bed + SLIP
        if (slipped || p.reachedGoal) return p.copy(lastStepDay = today)
        return p.copy(bed = maxOf(p.goalBed, p.bed - STEP), wake = maxOf(p.goalWake, p.wake - STEP), lastStepDay = today)
    }

    fun hhmm(nightMinute: Int): String { val m = clock(nightMinute); return "%02d:%02d".format(m / 60, m % 60) }
}
