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
}
