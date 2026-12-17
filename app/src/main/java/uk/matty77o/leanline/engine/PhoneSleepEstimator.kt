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

/** Estimates an overnight rest window from screen-off time. This is not a measurement of sleep. */
object PhoneSleepEstimator {
    fun infer(events: List<ScreenStateEvent>, nowMs: Long, zone: ZoneId): EstimatedSleepWindow? {
        var offAt: Long? = null
        val candidates = mutableListOf<Pair<Long, Long>>()
        events.sortedBy { it.timestampMs }.forEach { event ->
            if (!event.interactive) {
                if (offAt == null) offAt = event.timestampMs
            } else {
                val start = offAt
                if (start != null && event.timestampMs > start) candidates += start to event.timestampMs
                offAt = null
            }
        }
        return candidates.mapNotNull { (start, end) ->
            if (end > nowMs || end < nowMs - 20 * 60 * 60 * 1000L) return@mapNotNull null
            val hours = (end - start) / 3_600_000.0
            if (hours !in 3.5..16.0) return@mapNotNull null
            val localStart = Instant.ofEpochMilli(start).atZone(zone)
            val localEnd = Instant.ofEpochMilli(end).atZone(zone)
            if (!(localStart.hour >= 18 || localStart.hour < 6)) return@mapNotNull null
            if (localEnd.hour !in 3..14) return@mapNotNull null
            EstimatedSleepWindow(
                start, end, hours, localEnd.toLocalDate().toEpochDay(),
                localStart.hour * 60 + localStart.minute,
                localEnd.hour * 60 + localEnd.minute
            )
        }.maxByOrNull { it.endMs }
    }
}
