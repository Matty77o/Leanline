package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeizureSafetyTest {
    @Test fun restrictionIsExactlyFortyEightHours() {
        val start = 1_800_000_000_000L
        val events = listOf(SeizureEvent(start))
        assertTrue(SeizureSafety.isRestricted(events, start + SeizureSafety.RESTRICTION_MS - 1))
        assertFalse(SeizureSafety.isRestricted(events, start + SeizureSafety.RESTRICTION_MS))
        assertEquals(start + 48L * 60L * 60L * 1000L, SeizureSafety.restrictionEndMs(events))
    }
    @Test fun backdatedEventStillStartsRestrictionWhenItIsRecorded() {
        val eventTime = 1_800_000_000_000L - 24L * 60L * 60L * 1000L
        val pressed = 1_800_000_000_000L
        val event = SeizureEvent(eventTime, restrictionStartedAtMs = pressed)
        assertEquals(pressed + SeizureSafety.RESTRICTION_MS, SeizureSafety.restrictionEndMs(listOf(event)))
    }

    @Test fun laterEventRestartsFullRestriction() {
        val start = 1_800_000_000_000L
        val later = start + 12L * 60L * 60L * 1000L
        assertEquals(later + SeizureSafety.RESTRICTION_MS, SeizureSafety.restrictionEndMs(listOf(SeizureEvent(start), SeizureEvent(later))))
    }
}
