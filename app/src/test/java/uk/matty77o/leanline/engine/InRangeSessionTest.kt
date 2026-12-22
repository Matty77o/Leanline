package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.engine.InRangeSession.Reading
import uk.matty77o.leanline.engine.InRangeSession.Stop

class InRangeSessionTest {
    private val t0 = 1_900_000_000_000L
    private fun r(min: Int, v: Double) = Reading(t0 + min * 60_000L, v)
    private fun at(min: Int) = t0 + min * 60_000L

    @Test fun stopsAtSevenPointFive() = assertEquals(Stop.IN_RANGE, InRangeSession.check(t0, at(30), listOf(r(0, 11.0), r(25, 8.0), r(30, 7.4))))
    @Test fun keepsGoingWhileComingDownSlowly() = assertEquals(Stop.NONE, InRangeSession.check(t0, at(20), listOf(r(0, 11.0), r(10, 10.4), r(20, 9.8))))
    @Test fun stopsOnFastFall() = assertEquals(Stop.FALLING_FAST, InRangeSession.check(t0, at(20), listOf(r(0, 12.0), r(5, 11.8), r(20, 9.4))))
    @Test fun stopsWhenRising() = assertEquals(Stop.RISING, InRangeSession.check(t0, at(25), listOf(r(0, 11.0), r(25, 12.8))))
    @Test fun stopsWhenVeryHigh() = assertEquals(Stop.TOO_HIGH, InRangeSession.check(t0, at(10), listOf(r(0, 15.0), r(10, 16.9))))
    @Test fun stopsAfterFortyFiveMinutes() = assertEquals(Stop.TIME_UP, InRangeSession.check(t0, at(46), listOf(r(0, 11.0), r(45, 10.6))))
    @Test fun stopsWithoutReadings() = assertEquals(Stop.NO_READINGS, InRangeSession.check(t0, at(30), listOf(r(0, 11.0))))
}
