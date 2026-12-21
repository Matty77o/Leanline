package uk.matty77o.leanline.engine

/**
 * What glucose was doing when a seizure started, for people with diabetes. It only reports readings: low glucose when it
 * started is worth telling the diabetes team about; a low that only shows up afterwards wasn't there at the start.
 * Not a diagnosis, and never used for insulin doses.
 */
object SeizureGlucose {
    /** Hypoglycaemia is below 3.9 mmol/L (level 1); below 3.0 is level 2. */
    const val LOW = 3.9

    data class Reading(val epochMs: Long, val mmol: Double)
    data class Insulin(val epochMs: Long, val units: Double)

    enum class Finding(val label: String) {
        LOW_AT_START("Low glucose when it started"),
        NOT_LOW_AT_START("Glucose not low when it started"),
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
        val lastInsulinMs: Long?
    ) {
        /** One plain sentence for the app and the report. */
        fun text(): String = buildString {
            when (finding) {
                Finding.LOW_AT_START -> append("Glucose was low when it started (${f1(atStart ?: lowestBefore ?: 0.0)} mmol/L). Low glucose can bring on a seizure, so tell your diabetes team.")
                Finding.NOT_LOW_AT_START -> {
                    append("Glucose wasn't low when it started (${f1(atStart!!)} mmol/L).")
                    if (lowestAfter != null && lowestAfter < LOW) append(" It went low afterwards (${f1(lowestAfter)}), which wasn't there at the start.")
                }
                Finding.NO_READING -> append("There's no glucose reading from when it started.")
            }
            insulinUnits?.let { append(" Insulin recorded in the 4 hours before: ${f1(it)} units.") }
        }
    }

    private fun f1(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)

    fun check(atMs: Long, readings: List<Reading>, insulin: List<Insulin> = emptyList()): Result {
        val start = readings.filter { it.epochMs in (atMs - 15 * 60_000L)..atMs }.maxByOrNull { it.epochMs }
            ?: readings.filter { it.epochMs in (atMs + 1)..(atMs + 5 * 60_000L) }.minByOrNull { it.epochMs }
        val lowestBefore = readings.filter { it.epochMs in (atMs - 30 * 60_000L)..atMs }.minOfOrNull { it.mmol }
        val lowestAfter = readings.filter { it.epochMs in (atMs + 1)..(atMs + 2 * 3_600_000L) }.minOfOrNull { it.mmol }
        val finding = when {
            start != null && start.mmol < LOW -> Finding.LOW_AT_START
            start == null && lowestBefore != null && lowestBefore < LOW -> Finding.LOW_AT_START
            start != null -> Finding.NOT_LOW_AT_START
            else -> Finding.NO_READING
        }
        val ins = insulin.filter { it.epochMs in (atMs - 4 * 3_600_000L)..atMs && it.units > 0 }
        return Result(finding, start?.mmol, lowestBefore, lowestAfter, ins.sumOf { it.units }.takeIf { ins.isNotEmpty() }, ins.maxOfOrNull { it.epochMs })
    }
}
