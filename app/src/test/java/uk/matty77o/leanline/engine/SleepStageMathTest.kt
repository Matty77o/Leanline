package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SleepStageMathTest {
    private fun at(minute: Int) = Instant.parse("2026-12-17T00:00:00Z").plusSeconds(minute * 60L)

    @Test fun mergesOverlappingSessionsFromDifferentApps() {
        val intervals = listOf(at(0) to at(180), at(120) to at(240), at(240) to at(300))
        assertEquals(300, SleepStageMath.unionMinutes(intervals))
    }

    @Test fun ignoresInvalidAndZeroLengthIntervals() {
        assertEquals(30, SleepStageMath.unionMinutes(listOf(at(0) to at(30), at(20) to at(10), at(30) to at(30))))
    }

    @Test fun boundsStageBreakdownToMergedSessionDuration() {
        val result = SleepStageMath.bounded(
            deep = listOf(at(0) to at(100), at(50) to at(150)),
            rem = listOf(at(100) to at(200)),
            light = listOf(at(150) to at(250)),
            awake = listOf(at(250) to at(300)),
            sessionMinutes = 240
        )
        assertEquals(240, result.deepMinutes + result.remMinutes + result.lightMinutes + result.awakeMinutes)
    }

    @Test fun preservesStageDurationsWhenAlreadyWithinSession() {
        val result = SleepStageMath.bounded(
            deep = listOf(at(0) to at(30)),
            rem = listOf(at(30) to at(60)),
            light = listOf(at(60) to at(120)),
            awake = listOf(at(120) to at(130)),
            sessionMinutes = 150
        )
        assertEquals(30, result.deepMinutes)
        assertEquals(30, result.remMinutes)
        assertEquals(60, result.lightMinutes)
        assertEquals(10, result.awakeMinutes)
    }
}
