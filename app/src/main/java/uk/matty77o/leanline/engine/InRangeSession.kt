package uk.matty77o.leanline.engine

/**
 * "Exercise till I'm in range" (type 1 and type 2 diabetes): gentle exercise while glucose is high, watched live from
 * the CGM. It never predicts an amount; it stops on the readings: at 7.5 mmol/L or below, if glucose drops fast, if it
 * keeps rising or goes very high, after 45 minutes, or if readings stop coming in. No insulin or dosing advice.
 */
object InRangeSession {
    const val START_ABOVE = 10.0
    const val TARGET = 7.5
    /** At or above this, blood ketones are checked first (exercise isn't advised with raised ketones). */
    const val KETONE_CHECK = 13.9
    const val TOO_HIGH = 16.7
    const val MAX_MINUTES = 45
    /** A fall of this much in 15 minutes ends the session, so it can't overshoot into a low. */
    const val FAST_FALL_15 = 2.0
    /** A rise of this much over 20 minutes means it isn't working. */
    const val RISE_20 = 1.5

    enum class Stop { NONE, IN_RANGE, FALLING_FAST, RISING, TOO_HIGH, TIME_UP, NO_READINGS }
    data class Reading(val epochMs: Long, val mmol: Double)

    fun check(startMs: Long, nowMs: Long, readings: List<Reading>): Stop {
        val r = readings.filter { it.epochMs <= nowMs }.sortedBy { it.epochMs }
        val last = r.lastOrNull()
        if (last == null || nowMs - last.epochMs > 15 * 60_000L) return if (nowMs - startMs > 10 * 60_000L) Stop.NO_READINGS else Stop.NONE
        if (last.mmol <= TARGET) return Stop.IN_RANGE
        val ago15 = r.lastOrNull { it.epochMs <= last.epochMs - 14 * 60_000L && it.epochMs >= last.epochMs - 20 * 60_000L }
        if (ago15 != null && ago15.mmol - last.mmol >= FAST_FALL_15) return Stop.FALLING_FAST
        if (last.mmol >= TOO_HIGH && last.epochMs > startMs) return Stop.TOO_HIGH
        val atStart = r.lastOrNull { it.epochMs <= startMs } ?: r.firstOrNull { it.epochMs >= startMs }
        if (atStart != null && nowMs - startMs >= 20 * 60_000L && last.mmol - atStart.mmol >= RISE_20) return Stop.RISING
        if (nowMs - startMs >= MAX_MINUTES * 60_000L) return Stop.TIME_UP
        return Stop.NONE
    }

    fun message(stop: Stop, last: Double?): String = when (stop) {
        Stop.NONE -> ""
        Stop.IN_RANGE -> "You're at ${last?.let { String.format(java.util.Locale.UK, "%.1f", it) } ?: "7.5"} mmol/L, in range. Stop here and rest so you don't drift low."
        Stop.FALLING_FAST -> "It's dropping quickly, so stop now and rest. Keep an eye on it for the next hour so it doesn't go low."
        Stop.RISING, Stop.TOO_HIGH, Stop.TIME_UP -> "Exercise isn't bringing it down and it isn't safe to keep going. Stop, and follow the plan your diabetes team gave you for high sugar, including checking ketones. If you feel unwell, are being sick or ketones are high, get urgent medical help."
        Stop.NO_READINGS -> "I've lost your glucose readings, so I can't keep you safe. Stop and check your sugar before doing any more."
    }
}
