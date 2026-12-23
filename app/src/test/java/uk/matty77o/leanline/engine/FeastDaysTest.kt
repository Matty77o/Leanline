package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeastDaysTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay()

    @org.junit.Before fun uk() { FeastDays.chosen = FeastDays.defaultsFor("GB") }
    @org.junit.After fun reset() { FeastDays.chosen = null }

    @Test fun regionDefaults() {
        val gb = FeastDays.defaultsFor("GB")
        assertTrue(gb.containsAll(listOf("burns", "st_andrews", "christmas", "boxing", "eid_fitr", "eid_adha", "pancake", "easter")))
        assertTrue("thanksgiving" !in gb)
        val us = FeastDays.defaultsFor("US")
        assertTrue("thanksgiving" in us && "july_4" in us && "burns" !in us)
        val tr = FeastDays.defaultsFor("TR")
        assertTrue("eid_fitr" in tr && "christmas" !in tr && "hogmanay" in tr)
    }

    @Test fun untickingAHolidayTurnsItOff() {
        assertNotNull(FeastDays.on(d("2030-01-25")))
        FeastDays.chosen = FeastDays.defaultsFor("GB") - "burns"
        assertNull(FeastDays.on(d("2030-01-25")))
        assertNotNull(FeastDays.on(d("2030-12-25")))
    }

    @Test fun easterDates() {
        assertEquals(LocalDate.of(2030, 4, 21), FeastDays.easter(2030))
        assertEquals(LocalDate.of(2031, 4, 13), FeastDays.easter(2031))
        assertEquals(LocalDate.of(2038, 4, 25), FeastDays.easter(2038))
    }

    @Test fun fixedAndMovingFeasts() {
        listOf("2030-12-24", "2030-12-25", "2030-12-26", "2030-12-31", "2030-01-01", "2030-01-25", "2030-11-30", "2030-02-14",
            "2030-04-21", "2030-04-22", "2030-03-05", "2030-03-31", "2030-06-16").forEach { assertNotNull(it, FeastDays.on(d(it))) }
        assertNull(FeastDays.on(d("2030-07-08")))
    }

    @Test fun bothEidsEveryYear() {
        for (y in 2030..2040) {
            val names = FeastDays.forYear(y).map { it.name }
            // Usually two days each; one can share a date with another feast (Burns Night, say).
            assertTrue("$y", "Eid al-Fitr" in names && "Eid al-Adha" in names)
        }
    }

    @Test fun christmasAndNewYearShareOneRecoveryWeekAfterNewYear() {
        val eaten = mapOf(d("2030-12-25") to 3500.0, d("2031-01-01") to 2500.0)
        assertEquals(0.0, FeastDays.recoveryKcal(d("2030-12-28"), eaten, 1800.0), 0.01)        // gap days: not yet
        assertEquals(180.0, FeastDays.recoveryKcal(d("2031-01-02"), eaten, 1800.0), 0.01)      // capped at 10%
        assertEquals(180.0, FeastDays.recoveryKcal(d("2031-01-08"), eaten, 1800.0), 0.01)
        assertEquals(0.0, FeastDays.recoveryKcal(d("2031-01-09"), eaten, 1800.0), 0.01)        // then let go
        assertEquals(0.0, FeastDays.recoveryKcal(d("2030-12-25"), eaten, 1800.0), 0.01)        // never on the feast itself
    }

    @Test fun smallOveragesAreSharedEvenly() {
        val eaten = mapOf(d("2030-11-30") to 2500.0)
        assertEquals(100.0, FeastDays.recoveryKcal(d("2030-12-01"), eaten, 1800.0), 0.01)
        assertEquals(0.0, FeastDays.recoveryKcal(d("2030-12-01"), mapOf(d("2030-11-30") to 400.0), 1800.0), 0.01)   // half-logged day ignored
    }
}
