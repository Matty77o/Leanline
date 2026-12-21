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
    fun restrictionEndMs(events: List<SeizureEvent>): Long = events.maxOfOrNull { it.restrictionStartedAtMs + RESTRICTION_MS } ?: 0L
    fun isRestricted(events: List<SeizureEvent>, nowMs: Long): Boolean = nowMs < restrictionEndMs(events)
    fun remainingMs(events: List<SeizureEvent>, nowMs: Long): Long = (restrictionEndMs(events) - nowMs).coerceAtLeast(0L)
}
