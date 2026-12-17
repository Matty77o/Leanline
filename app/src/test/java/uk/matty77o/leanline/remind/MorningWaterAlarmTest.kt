package uk.matty77o.leanline.remind

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime
import uk.matty77o.leanline.data.Dates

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
        assertEquals("2026-12-17T23:00", next.toLocalDateTime().toString())
    }
}
