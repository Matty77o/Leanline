package uk.matty77o.leanline.engine

import java.time.Instant
import java.time.ZoneId

data class ScreenStateEvent(val timestampMs: Long, val interactive: Boolean)
data class EstimatedSleepWindow(
    val startMs: Long,
    val endMs: Long,
    val hours: Double,
    val wakeEpochDay: Long,
    val bedtimeMinute: Int,
    val wakeMinute: Int
)

/**
 * Estimates an overnight rest window from screen on/off times. This is not a measurement of sleep.
 *
 * A notification or a glance at the clock lights the screen for a few seconds, so those don't count
 * as waking up. A screen-on only counts as "awake" if it lasts [MIN_AWAKE_MS] or longer. A short
 * real check during the night (for example, checking the time, then going back to sleep) is also
 * bridged when it is shorter than [MAX_NIGHT_CHECK_MS] and happens before 05:00.
 */
object PhoneSleepEstimator {
    const val MIN_AWAKE_MS = 3 * 60_000L
    const val MAX_NIGHT_CHECK_MS = 10 * 60_000L

    /** Screen-on periods, from on to off (or to "now" if still on). */
    internal fun screenOnPeriods(events: List<ScreenStateEvent>, nowMs: Long): List<Pair<Long, Long>> {
        val periods = mutableListOf<Pair<Long, Long>>()
        var onAt: Long? = null
        var sawAny = false
        events.sortedBy { it.timestampMs }.forEach { e ->
            if (e.interactive) {
                if (onAt == null) onAt = e.timestampMs
            } else {
                // A screen-off with no earlier screen-on in the data: assume it was on just before.
                val start = onAt ?: if (!sawAny) e.timestampMs - MIN_AWAKE_MS else null
                if (start != null) periods += start to e.timestampMs
                onAt = null
            }
            sawAny = true
        }
        onAt?.let { periods += it to nowMs }
        return periods
    }

    fun infer(events: List<ScreenStateEvent>, nowMs: Long, zone: ZoneId): EstimatedSleepWindow? {
        val on = screenOnPeriods(events, nowMs)
        // Real use only: brief lights from notifications are ignored.
        val awake = on.filter { (a, b) -> b - a >= MIN_AWAKE_MS }.filterIndexed { idx, (a, b) ->
            // Short night-time checks (before 05:00) don't end the night, as long as the phone
            // goes back off for a while afterwards.
            val hour = Instant.ofEpochMilli(a).atZone(zone).hour
            val isNight = hour < 5
            val shortCheck = b - a < MAX_NIGHT_CHECK_MS
            !(isNight && shortCheck && b < nowMs)
        }
        if (awake.isEmpty()) return null
        val candidates = awake.zipWithNext { prev, next -> prev.second to next.first }
        return candidates.mapNotNull { (start, end) ->
            if (end > nowMs || end < nowMs - 20 * 60 * 60 * 1000L) return@mapNotNull null
            val hours = (end - start) / 3_600_000.0
            if (hours !in 3.5..16.0) return@mapNotNull null
            val localStart = Instant.ofEpochMilli(start).atZone(zone)
            val localEnd = Instant.ofEpochMilli(end).atZone(zone)
            if (!(localStart.hour >= 18 || localStart.hour < 6)) return@mapNotNull null
            if (localEnd.hour !in 3..14) return@mapNotNull null
            EstimatedSleepWindow(start, end, hours, localEnd.toLocalDate().toEpochDay(),
                localStart.hour * 60 + localStart.minute, localEnd.hour * 60 + localEnd.minute)
        }.maxByOrNull { it.endMs }
    }
}
