package uk.matty77o.leanline.engine

/**
 * What glucose was doing when a seizure started, for people with diabetes. It only reports readings: low glucose when it
 * started is worth telling the diabetes team about; a low that only shows up afterwards wasn't there at the start.
 * Not a diagnosis, and never used for insulin doses.
 */
object SeizureGlucose {
    /** Hypoglycaemia is below 3.9 mmol/L (level 1); below 3.0 is level 2. */
    const val LOW = 3.9
    /** At or above this when it started, it's not put down to glucose, however many lows there were that day. */
    const val CLEARLY_NOT_LOW = 6.0

    data class Reading(val epochMs: Long, val mmol: Double)
    data class Insulin(val epochMs: Long, val units: Double)

    enum class Finding(val label: String) {
        LOW_AT_START("Possibly Diabetes Induced"),
        NOT_LOW_AT_START("Possibly Epilepsy Induced"),
        NO_READING("No glucose reading when it started")
    }

    data class Result(
        val finding: Finding,
        /** The reading nearest the start: the last one up to 15 minutes before, or the first up to 5 minutes after. */
        val atStart: Double?,
        /** Lowest in the 30 minutes before it started. */
        val lowestBefore: Double?,
        /** Lowest in the 2 hours after. */
        val lowestAfter: Double?,
        /** Insulin recorded (in Nightscout) in the 4 hours before, if any was found. */
        val insulinUnits: Double?,
        val lastInsulinMs: Long?,
        /** Separate lows (below 3.9) in the 24 hours before it started. */
        val lowsBefore: Int = 0
    ) {
        /** One plain sentence for the app and the report. */
        fun text(): String = buildString {
            when (finding) {
                Finding.LOW_AT_START -> when {
                    atStart != null && atStart < LOW -> append("Glucose was low when it started (${f1(atStart)} mmol/L).")
                    atStart != null -> append("Glucose was ${f1(atStart)} mmol/L when it started, under 6, after lows earlier in the day.")
                    else -> append("No reading from when it started, but glucose had been going low.")
                }.also { append(" Low glucose can bring on a seizure, so tell your diabetes team.") }
                Finding.NOT_LOW_AT_START -> {
                    append(if (atStart!! >= CLEARLY_NOT_LOW) "Glucose was ${f1(atStart)} mmol/L when it started, 6 or more, so not put down to glucose." else "Glucose wasn't low when it started (${f1(atStart)} mmol/L), with no lows earlier.")
                    if (lowestAfter != null && lowestAfter < LOW) append(" It went low afterwards (${f1(lowestAfter)}), which wasn't there at the start.")
                }
                Finding.NO_READING -> append("There's no glucose reading from when it started.")
            }
            if (lowsBefore > 0) append(" $lowsBefore low${if (lowsBefore == 1) "" else "s"} in the 24 hours before.")
            insulinUnits?.let { append(" Insulin recorded in the 4 hours before: ${f1(it)} units.") }
        }
    }

    private fun f1(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)

    fun check(atMs: Long, readings: List<Reading>, insulin: List<Insulin> = emptyList()): Result {
        val start = readings.filter { it.epochMs in (atMs - 15 * 60_000L)..atMs }.maxByOrNull { it.epochMs }
            ?: readings.filter { it.epochMs in (atMs + 1)..(atMs + 5 * 60_000L) }.minByOrNull { it.epochMs }
        val lowestBefore = readings.filter { it.epochMs in (atMs - 30 * 60_000L)..atMs }.minOfOrNull { it.mmol }
        val lowestAfter = readings.filter { it.epochMs in (atMs + 1)..(atMs + 2 * 3_600_000L) }.minOfOrNull { it.mmol }
        val lows = lowEpisodes(readings.filter { it.epochMs in (atMs - 24 * 3_600_000L)..atMs })
        // Low when it started, or lows earlier in the day, point to glucose. The one exception: 6.0 mmol/L or more
        // when it started. A low only afterwards never counts.
        val finding = when {
            start != null && start.mmol >= CLEARLY_NOT_LOW -> Finding.NOT_LOW_AT_START
            start != null && start.mmol < LOW -> Finding.LOW_AT_START
            lows > 0 -> Finding.LOW_AT_START
            start == null && lowestBefore != null && lowestBefore < LOW -> Finding.LOW_AT_START
            start != null -> Finding.NOT_LOW_AT_START
            else -> Finding.NO_READING
        }
        val ins = insulin.filter { it.epochMs in (atMs - 4 * 3_600_000L)..atMs && it.units > 0 }
        return Result(finding, start?.mmol, lowestBefore, lowestAfter, ins.sumOf { it.units }.takeIf { ins.isNotEmpty() }, ins.maxOfOrNull { it.epochMs }, lows)
    }

    /** Counts separate lows: a run of readings below 3.9 is one low, ending when a reading is back at 3.9 or more. */
    fun lowEpisodes(readings: List<Reading>): Int {
        var n = 0; var inLow = false
        readings.sortedBy { it.epochMs }.forEach { r -> if (r.mmol < LOW) { if (!inLow) n++; inLow = true } else inLow = false }
        return n
    }
}
