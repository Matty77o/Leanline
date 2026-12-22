package uk.matty77o.leanline.engine

/** A seizure event reported by the app user; this is not a medical diagnosis. */
data class SeizureEvent(
    /** When it happened (started), as entered. */
    val recordedAtMs: Long,
    val notes: String = "",
    /** Null when nobody knows how long it lasted. */
    val durationSec: Int? = null,
    /** True for shaking or jerking, false for none, null when not sure. */
    val convulsive: Boolean? = null,
    /** When the user recorded this event; the 48-hour pause starts here, even if the event time is backdated. */
    val restrictionStartedAtMs: Long = recordedAtMs
)

object SeizureSafety {
    const val RESTRICTION_MS: Long = 48L * 60L * 60L * 1000L
    /** Every calendar day touched by a 48-hour pause (from each seizure, and any extension up to [extendedEndMs]). */
    fun pauseDays(events: List<SeizureEvent>, zone: java.time.ZoneId, extendedEndMs: Long = 0L): Set<Long> {
        fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
        val spans = events.map { it.restrictionStartedAtMs to it.restrictionStartedAtMs + RESTRICTION_MS } +
            (if (extendedEndMs > 0) listOf((extendedEndMs - RESTRICTION_MS) to extendedEndMs) else emptyList())
        return spans.flatMap { (a, b) -> (day(a)..day(b)).toList() }.toSet()
    }

    fun restrictionEndMs(events: List<SeizureEvent>): Long = events.maxOfOrNull { it.restrictionStartedAtMs + RESTRICTION_MS } ?: 0L
    fun isRestricted(events: List<SeizureEvent>, nowMs: Long): Boolean = nowMs < restrictionEndMs(events)
    fun remainingMs(events: List<SeizureEvent>, nowMs: Long): Long = (restrictionEndMs(events) - nowMs).coerceAtLeast(0L)
}
