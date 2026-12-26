package uk.matty77o.leanline.engine

/**
 * Rewards and forfeits. Pure Kotlin so it can be tested.
 *
 * Rewards are meant to be hard to get, and are worked out from your history (so they can't be faked). Each needs a
 * run of days in a row; one day that doesn't qualify starts the run again. Pause days (a seizure pause, a break, a
 * shielded day) are skipped: they don't count, and they don't break a run.
 *
 * Forfeits: after a slip yesterday (over by 300+ kcal, nothing logged, or under 2,500 steps) today gets one: a task
 * with a deadline, and a penalty if it isn't done. Calorie penalties never take you below the safe minimum (the
 * dashboard keeps that floor), and there are no forfeits when exercise isn't safe, on a break or on a gentle day.
 */
object Rewards {
    enum class Kind(val title: String, val emoji: String, val needs: Int, val how: String, val gives: String,
                    val minSteps: Int = 0, val within: Boolean = false, val logged: Boolean = false, val avgSteps: Int = 0) {
        DAY_OFF("Day off", "🛋️", 30, "30 days in a row logged and within your calories, averaging 8,000+ steps",
            "A 24-hour break: no exercise, alarms, lock or calorie logging", within = true, avgSteps = 8_000),
        TREAT("Treat day", "🍰", 10, "10 days in a row of 10,000+ steps", "+250 kcal on today's budget", minSteps = 10_000),
        PASS("Forfeit pass", "🎟️", 14, "14 days in a row logged and within your calories", "Cancels a forfeit", within = true),
        LOCK_SKIP("Lock skip", "🔓", 21, "21 days in a row of 9,000+ steps", "Skips your next exercise lock", minSteps = 9_000),
        QUIET("Quiet hours", "🔕", 7, "7 days in a row within your calories with 10,000+ steps", "Hourly move alarm off for 4 hours",
            minSteps = 10_000, within = true),
        TAKEAWAY("Takeaway night", "🍕", 42, "42 days in a row logged and within your calories", "+500 kcal on today's budget", within = true),
        SHIELD("Streak shield", "🛡️", 21, "21 days in a row with everything logged", "Covers yesterday: no forfeit and your runs carry on",
            logged = true);
    }

    const val TREAT_KCAL = 250.0
    const val TAKEAWAY_KCAL = 500.0
    const val FORFEIT_KCAL = 300.0
    const val OVER_BY = 300.0
    const val LOW_STEPS = 2500
    const val LOGGED_KCAL = 800.0
    const val QUIET_MINUTES = 240

    /** One past day. [allowedKcal] is what the day allowed (typical day plus any treat or forfeit). */
    data class Day(val epochDay: Long, val steps: Int?, val eatenKcal: Double, val allowedKcal: Double, val skip: Boolean = false)

    fun logged(d: Day) = d.eatenKcal >= LOGGED_KCAL
    fun within(d: Day) = logged(d) && d.eatenKcal <= d.allowedKcal + 50.0

    private fun qualifies(k: Kind, d: Day): Boolean =
        (!k.within || within(d)) && (!k.logged || logged(d)) && (k.minSteps == 0 || (d.steps ?: 0) >= k.minSteps)

    data class Progress(val kind: Kind, val run: Int, val earned: Int)

    /** How far through each reward you are now, and how many you've earned in total. Today isn't counted. */
    fun progress(days: List<Day>): List<Progress> = Kind.entries.map { k ->
        var run = 0; var earned = 0; var stepsSum = 0
        for (d in days.sortedBy { it.epochDay }) {
            if (d.skip) continue
            if (!qualifies(k, d)) { run = 0; stepsSum = 0; continue }
            run++; stepsSum += d.steps ?: 0
            if (run >= k.needs) {
                if (k.avgSteps == 0 || stepsSum / run >= k.avgSteps) earned++
                run = 0; stepsSum = 0
            }
        }
        Progress(k, run, earned)
    }

    // ---------- forfeits ----------
    enum class SlipKind { OVER, UNLOGGED, LOW_STEPS }
    data class Slip(val kind: SlipKind, val reason: String)

    /** Why yesterday earns a forfeit today, or null. */
    fun slip(yesterday: Day?): Slip? {
        if (yesterday == null || yesterday.skip) return null
        return when {
            !logged(yesterday) -> Slip(SlipKind.UNLOGGED, "Nothing (or hardly anything) logged yesterday")
            yesterday.eatenKcal > yesterday.allowedKcal + OVER_BY ->
                Slip(SlipKind.OVER, "Over by ${(yesterday.eatenKcal - yesterday.allowedKcal).toInt()} kcal yesterday")
            yesterday.steps != null && yesterday.steps < LOW_STEPS -> Slip(SlipKind.LOW_STEPS, "Only ${yesterday.steps} steps yesterday")
            else -> null
        }
    }

    enum class Task(val text: String, val deadlineMin: Int, val emoji: String) {
        WALK_5K("Walk 5,000 steps by 6pm", 18 * 60, "🚶"),
        MORNING_3K("Walk 3,000 steps by midday", 12 * 60, "🌅"),
        STEPS_8K("Walk 8,000 steps by 8pm", 20 * 60, "🥾"),
        WATER("Drink 1.5 litres of water by 6pm", 18 * 60, "💧"),
        NO_SNACKS("No snacks logged before 6pm", 18 * 60, "🚫"),
        LOG_EARLY("Log breakfast and lunch by 3pm", 15 * 60, "📝"),
        WORKOUT("Do a 15-minute workout by 8pm", 20 * 60, "💪");
    }

    enum class Penalty(val text: String, val emoji: String) {
        KCAL_300("300 kcal comes off today's budget", "🔥"),
        KCAL_TWO_DAYS("150 kcal comes off today and tomorrow", "📉"),
        EXTRA_LOCK("${uk.matty77o.leanline.lemy.LemyName.value} locks your phone for an extra workout", "🔒"),
        LOSE_TREAT("You lose a Treat day", "🍰");
    }

    /** What's been done so far today, for checking a task. */
    data class TaskCheck(val steps: Int = 0, val waterMl: Int = 0, val snackEntriesBeforeDeadline: Int = 0,
                         val breakfast: Boolean = false, val lunch: Boolean = false, val workoutMin: Double = 0.0)

    fun done(t: Task, c: TaskCheck): Boolean = when (t) {
        Task.WALK_5K -> c.steps >= 5_000
        Task.MORNING_3K -> c.steps >= 3_000
        Task.STEPS_8K -> c.steps >= 8_000
        Task.WATER -> c.waterMl >= 1_500
        Task.NO_SNACKS -> c.snackEntriesBeforeDeadline == 0
        Task.LOG_EARLY -> c.breakfast && c.lunch
        Task.WORKOUT -> c.workoutMin >= 15.0
    }

    fun tasksFor(s: SlipKind): List<Task> = when (s) {
        SlipKind.OVER -> listOf(Task.WALK_5K, Task.NO_SNACKS, Task.STEPS_8K, Task.WORKOUT)
        SlipKind.UNLOGGED -> listOf(Task.LOG_EARLY, Task.WATER, Task.WALK_5K)
        SlipKind.LOW_STEPS -> listOf(Task.MORNING_3K, Task.WALK_5K, Task.STEPS_8K, Task.WORKOUT)
    }

    /**
     * Picks today's task and penalty. Tasks need at least 3 hours before their deadline. Penalties that can't apply
     * (no lock set up, no treat to lose) are left out. Seeded by the day so reopening the app doesn't re-roll.
     */
    fun pick(s: SlipKind, day: Long, minuteNow: Int, lockOn: Boolean, treats: Int): Pair<Task, Penalty>? {
        val rnd = kotlin.random.Random(day * 31 + s.ordinal)
        val tasks = tasksFor(s).filter { it.deadlineMin - minuteNow >= 180 }
        if (tasks.isEmpty()) return null
        val penalties = Penalty.entries.filter { (it != Penalty.EXTRA_LOCK || lockOn) && (it != Penalty.LOSE_TREAT || treats > 0) }
        return tasks.random(rnd) to penalties.random(rnd)
    }

    enum class Status { PENDING, DONE, APPLIED, PASSED }

    /** Where a forfeit stands. Once settled it stays settled. "No snacks" is only done once the deadline has passed. */
    fun resolve(status: Status, task: Task, check: TaskCheck, minuteOfDay: Int): Status = when {
        status != Status.PENDING -> status
        task == Task.NO_SNACKS && check.snackEntriesBeforeDeadline > 0 -> Status.APPLIED
        task != Task.NO_SNACKS && done(task, check) -> Status.DONE
        minuteOfDay >= task.deadlineMin -> if (task == Task.NO_SNACKS) Status.DONE else Status.APPLIED
        else -> Status.PENDING
    }
}
