package uk.matty77o.leanline.remind

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class MorningWaterAlarmTest {
    @Test fun schedulesAtChosenTimeWhenStillBeforeIt() {
        val now = ZonedDateTime.parse("2026-12-17T08:30:00+00:00[Europe/London]")
        val next = WaterPrefs.nextMorningTrigger(now, 9)
        assertEquals("2026-12-17T09:00", next.toLocalDateTime().toString())
    }

    @Test fun catchesUpImmediatelyWhenAppOpensWithinOneHourAfterStart() {
        val now = ZonedDateTime.parse("2026-12-17T09:20:00+00:00[Europe/London]")
        val next = WaterPrefs.nextMorningTrigger(now, 9)
        assertEquals(now.plusSeconds(5), next)
    }

    @Test fun schedulesTomorrowWhenMorningWindowHasPassed() {
        val now = ZonedDateTime.parse("2026-12-17T10:05:00+00:00[Europe/London]")
        val next = WaterPrefs.nextMorningTrigger(now, 9)
        assertEquals("2026-12-18T09:00", next.toLocalDateTime().toString())
    }

    @Test fun clampsInvalidHour() {
        val now = ZonedDateTime.parse("2026-12-17T06:00:00+00:00[Europe/London]")
        val next = WaterPrefs.nextMorningTrigger(now, 30)
        // Never inside quiet hours (23:00–08:00): an invalid hour is clamped to 22:00 at the latest.
        assertEquals("2026-12-17T22:00", next.toLocalDateTime().toString())
    }

    @Test fun neverBeforeEight() {
        val now = ZonedDateTime.parse("2026-12-17T05:00:00+00:00[Europe/London]")
        val next = WaterPrefs.nextMorningTrigger(now, 6)
        assertEquals("2026-12-17T08:00", next.toLocalDateTime().toString())
    }
}
