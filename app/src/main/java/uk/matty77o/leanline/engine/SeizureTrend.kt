package uk.matty77o.leanline.engine

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Seizures per calendar month, for the trend line in the doctor's report. */
object SeizureTrend {
    /**
     * Counts per month ending with the month of [endDay]. Starts at the first recorded seizure's month, but shows at least
     * [minMonths] and at most [maxMonths] months, so a single event still draws as a line with months either side.
     */
    fun monthly(events: List<SeizureEvent>, endDay: Long, zone: ZoneId, minMonths: Int = 6, maxMonths: Int = 12): List<Pair<YearMonth, Int>> {
        val end = YearMonth.from(java.time.LocalDate.ofEpochDay(endDay))
        val months = events.map { YearMonth.from(Instant.ofEpochMilli(it.recordedAtMs).atZone(zone)) }
        val first = months.minOrNull() ?: end
        val span = (java.time.temporal.ChronoUnit.MONTHS.between(first, end) + 1).toInt().coerceIn(minMonths, maxMonths)
        return (span - 1 downTo 0).map { back -> end.minusMonths(back.toLong()).let { m -> m to months.count { it == m } } }
    }

    /** The same months, split by what glucose showed when each seizure started (null = not checked, e.g. no diabetes). */
    fun monthlyByFinding(events: List<SeizureEvent>, finding: (SeizureEvent) -> SeizureGlucose.Finding?, endDay: Long, zone: ZoneId,
                         minMonths: Int = 6, maxMonths: Int = 12): List<Pair<YearMonth, Map<SeizureGlucose.Finding?, Int>>> =
        monthly(events, endDay, zone, minMonths, maxMonths).map { (m, _) ->
            m to events.filter { YearMonth.from(Instant.ofEpochMilli(it.recordedAtMs).atZone(zone)) == m }.groupingBy(finding).eachCount()
        }
}
