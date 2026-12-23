package uk.matty77o.leanline.engine

/**
 * Rewards and forfeits. Pure Kotlin so it can be tested.
 *
 * Rewards are meant to be hard to get, and are worked out from your history (so they can't be faked):
 * - Day off: 21 days in a row logged and within your calories, averaging 7,000+ steps. Spend it for a 24-hour break
 *   that keeps every run going.
 * - Treat: 7 days in a row of 10,000+ steps. Spend it for +250 kcal on one day.
 * - Forfeit pass: 10 days in a row logged and within your calories. Spend it to cancel a forfeit.
 *
 * Forfeits: after a slip yesterday (over by 300+ kcal, nothing logged, or under 2,500 steps) today gets one:
 * walk 5,000 steps by 6pm, or 300 kcal comes off today's budget. Never below the safe minimum (the dashboard keeps
 * that floor), and never when exercise isn't safe or you're on a break.
 *
 * Pause days (seizure, earned day off) are skipped: they don't count, and they don't break a run. A free break
 * ("I want a break" without a token) resets the runs, since rewards are for effort.
 */
object Rewards {
    enum class Kind(val title: String, val emoji: String, val needs: Int, val how: String) {
        DAY_OFF("Day off", "🛋️", 21, "21 days in a row logged and within your calories, averaging 7,000+ steps"),
        TREAT("Treat day", "🍰", 7, "7 days in a row of 10,000+ steps"),
        PASS("Forfeit pass", "🎟️", 10, "10 days in a row logged and within your calories")
    }

    const val TREAT_KCAL = 250.0
    const val FORFEIT_KCAL = 300.0
    const val FORFEIT_STEPS = 5000
    const val FORFEIT_DEADLINE_MIN = 18 * 60
    const val OVER_BY = 300.0
    const val LOW_STEPS = 2500
    const val LOGGED_KCAL = 800.0

    /** One past day. [allowedKcal] is what the day allowed (typical day plus any treat or forfeit). */
    data class Day(val epochDay: Long, val steps: Int?, val eatenKcal: Double, val allowedKcal: Double,
                   val skip: Boolean = false, val freeBreak: Boolean = false)

    fun logged(d: Day) = d.eatenKcal >= LOGGED_KCAL
    fun within(d: Day) = logged(d) && d.eatenKcal <= d.allowedKcal + 50.0

    data class Progress(val kind: Kind, val run: Int, val earned: Int)

    /** How far through each reward you are now, and how many you've earned in total. Today isn't counted. */
    fun progress(days: List<Day>): List<Progress> = Kind.entries.map { k ->
        var run = 0; var earned = 0; var stepsSum = 0
        for (d in days.sortedBy { it.epochDay }) {
            if (d.skip) continue
            val ok = !d.freeBreak && when (k) {
                Kind.DAY_OFF -> within(d)
                Kind.TREAT -> (d.steps ?: 0) >= 10_000
                Kind.PASS -> within(d)
            }
            if (!ok) { run = 0; stepsSum = 0; continue }
            run++; stepsSum += d.steps ?: 0
            if (run >= k.needs) {
                if (k != Kind.DAY_OFF || stepsSum / run >= 7_000) earned++
                run = 0; stepsSum = 0
            }
        }
        Progress(k, run, earned)
    }

    /** Why yesterday earns a forfeit today, or null. */
    fun slip(yesterday: Day?): String? {
        if (yesterday == null || yesterday.skip || yesterday.freeBreak) return null
        return when {
            !logged(yesterday) -> "Nothing (or hardly anything) logged yesterday"
            yesterday.eatenKcal > yesterday.allowedKcal + OVER_BY -> "Over by ${(yesterday.eatenKcal - yesterday.allowedKcal).toInt()} kcal yesterday"
            yesterday.steps != null && yesterday.steps < LOW_STEPS -> "Only ${yesterday.steps} steps yesterday"
            else -> null
        }
    }

    enum class Status { PENDING, DONE, APPLIED, PASSED }

    /** Where today's forfeit stands now. Once APPLIED, DONE or PASSED it stays that way. */
    fun resolve(status: Status, stepsToday: Int, minuteOfDay: Int): Status = when {
        status != Status.PENDING -> status
        stepsToday >= FORFEIT_STEPS -> Status.DONE   // checked at 6pm by a background job, so later steps don't count
        minuteOfDay >= FORFEIT_DEADLINE_MIN -> Status.APPLIED
        else -> Status.PENDING
    }
}
