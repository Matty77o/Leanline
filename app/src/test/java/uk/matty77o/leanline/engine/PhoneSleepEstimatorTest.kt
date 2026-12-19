package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PhoneSleepEstimatorTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test fun estimatesOvernightScreenOffWindow() {
        val result = PhoneSleepEstimator.infer(
            listOf(ScreenStateEvent(at(16, 22, 30), false), ScreenStateEvent(at(17, 7, 15), true)),
            at(17, 12), zone
        )!!
        assertEquals(8.75, result.hours, 0.01)
        assertEquals(LocalDate.of(2026, 12, 17).toEpochDay(), result.wakeEpochDay)
        assertEquals(22 * 60 + 30, result.bedtimeMinute)
        assertEquals(7 * 60 + 15, result.wakeMinute)
    }

    @Test fun rejectsLongDaytimePhoneIdlePeriod() {
        assertNull(PhoneSleepEstimator.infer(
            listOf(ScreenStateEvent(at(16, 9), false), ScreenStateEvent(at(16, 15), true)),
            at(16, 18), zone
        ))
    }

    @Test fun rejectsShortAndStalePeriods() {
        assertNull(PhoneSleepEstimator.infer(
            listOf(ScreenStateEvent(at(16, 23), false), ScreenStateEvent(at(17, 1), true)),
            at(17, 12), zone
        ))
        assertNull(PhoneSleepEstimator.infer(
            listOf(ScreenStateEvent(at(15, 22), false), ScreenStateEvent(at(16, 7), true)),
            at(17, 12), zone
        ))
    }

    @Test fun latestValidOvernightWindowWins() {
        val result = PhoneSleepEstimator.infer(
            listOf(
                ScreenStateEvent(at(15, 22), false), ScreenStateEvent(at(16, 7), true),
                ScreenStateEvent(at(16, 23), false), ScreenStateEvent(at(17, 7), true)
            ), at(17, 12), zone
        )!!
        assertEquals(at(17, 7), result.endMs)
    }

    private fun on(day: Int, h: Int, m: Int = 0, s: Int = 0) =
        ScreenStateEvent(LocalDate.of(2026, 12, day).atTime(h, m, s).atZone(zone).toInstant().toEpochMilli(), true)
    private fun off(day: Int, h: Int, m: Int = 0, s: Int = 0) =
        ScreenStateEvent(LocalDate.of(2026, 12, day).atTime(h, m, s).atZone(zone).toInstant().toEpochMilli(), false)

    @Test fun notificationWakesDontEndTheNight() {
        val result = PhoneSleepEstimator.infer(listOf(
            on(16, 22, 0), off(16, 23, 0),
            on(17, 1, 12, 0), off(17, 1, 12, 8),   // notification lit the screen for 8 s
            on(17, 3, 40, 0), off(17, 3, 40, 15),  // another one
            on(17, 7, 30), off(17, 8, 0)
        ), at(17, 12), zone)!!
        assertEquals(23 * 60, result.bedtimeMinute)
        assertEquals(7 * 60 + 30, result.wakeMinute)
        assertEquals(8.5, result.hours, 0.01)
    }

    @Test fun shortNightCheckIsBridged() {
        val result = PhoneSleepEstimator.infer(listOf(
            on(16, 22, 0), off(16, 23, 30),
            on(17, 2, 0), off(17, 2, 5),           // checked the phone for 5 minutes at 2 am
            on(17, 7, 0), off(17, 7, 20)
        ), at(17, 12), zone)!!
        assertEquals(23 * 60 + 30, result.bedtimeMinute)
        assertEquals(7 * 60, result.wakeMinute)
    }

    @Test fun realMorningUseEndsTheNight() {
        val result = PhoneSleepEstimator.infer(listOf(
            on(16, 22, 0), off(16, 23, 0),
            on(17, 6, 10), off(17, 6, 40),         // 30 minutes of use at 6:10 = awake
            on(17, 9, 0), off(17, 9, 30)
        ), at(17, 12), zone)!!
        assertEquals(6 * 60 + 10, result.wakeMinute)
    }
}
