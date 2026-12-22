package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeizureGlucoseTest {
    private val at = 1_900_000_000_000L
    private fun r(min: Int, mmol: Double) = SeizureGlucose.Reading(at + min * 60_000L, mmol)

    @Test fun lowAtStartIsFlagged() {
        val res = SeizureGlucose.check(at, listOf(r(-20, 4.4), r(-5, 2.9), r(10, 3.5)))
        assertEquals(SeizureGlucose.Finding.LOW_AT_START, res.finding)
        assertEquals(2.9, res.atStart!!, 0.0)
    }

    @Test fun lowOnlyAfterwardsIsNotLowAtStart() {
        val res = SeizureGlucose.check(at, listOf(r(-5, 6.2), r(20, 3.1)))
        assertEquals(SeizureGlucose.Finding.NOT_LOW_AT_START, res.finding)  // low only afterwards
        assertTrue(res.text().contains("went low afterwards"))
    }

    @Test fun noReadingNearTheStart() = assertEquals(SeizureGlucose.Finding.NO_READING, SeizureGlucose.check(at, listOf(r(-60, 5.0), r(30, 5.5))).finding)

    @Test fun insulinInTheFourHoursBefore() {
        val res = SeizureGlucose.check(at, listOf(r(-3, 5.0)), listOf(SeizureGlucose.Insulin(at - 60 * 60_000L, 4.0), SeizureGlucose.Insulin(at - 5 * 3_600_000L, 9.0)))
        assertEquals(4.0, res.insulinUnits!!, 0.0)
    }
}

class SeizurePauseDaysTest {
    @Test fun coversEveryDayOfTheFortyEightHours() {
        val z = java.time.ZoneId.of("Europe/London")
        val start = java.time.LocalDateTime.of(2030, 3, 10, 22, 0).atZone(z).toInstant().toEpochMilli()
        val days = SeizureSafety.pauseDays(listOf(SeizureEvent(start)), z)
        val d0 = java.time.LocalDate.of(2030, 3, 10).toEpochDay()
        assertEquals(setOf(d0, d0 + 1, d0 + 2), days)
    }
}

class SeizureLowsTest {
    private val at = 1_900_000_000_000L
    private fun r(min: Int, mmol: Double) = SeizureGlucose.Reading(at + min * 60_000L, mmol)

    @Test fun repeatedLowsWithNoReadingAtStart() {
        val res = SeizureGlucose.check(at, listOf(r(-900, 3.2), r(-890, 3.4), r(-880, 5.0), r(-500, 3.1), r(-490, 6.0)))
        assertEquals(2, res.lowsBefore)
        assertEquals(SeizureGlucose.Finding.LOW_AT_START, res.finding)
    }

    @Test fun sixOrMoreAtStartIsNeverPutDownToGlucose() {
        val res = SeizureGlucose.check(at, listOf(r(-900, 3.2), r(-880, 5.0), r(-500, 3.1), r(-490, 6.0), r(-4, 6.5)))
        assertEquals(SeizureGlucose.Finding.NOT_LOW_AT_START, res.finding)
        assertTrue(res.text().contains("2 lows in the 24 hours before"))
    }

    @Test fun underSixAfterLowsEarlierCounts() {
        val res = SeizureGlucose.check(at, listOf(r(-500, 3.1), r(-490, 6.0), r(-4, 5.4)))
        assertEquals(SeizureGlucose.Finding.LOW_AT_START, res.finding)
    }

    @Test fun underSixWithNoLowsIsNotGlucose() =
        assertEquals(SeizureGlucose.Finding.NOT_LOW_AT_START, SeizureGlucose.check(at, listOf(r(-500, 5.1), r(-4, 5.4))).finding)
}
