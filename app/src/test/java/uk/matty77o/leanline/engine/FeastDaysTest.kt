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

    @Test fun holidaySeasonIsBurnedOffAfterNewYear() {
        // Christmas Day logged at 3,500; the other feasts not logged, so assumed 1.5 × 1,800 = 2,700.
        val eaten = mapOf(d("2030-12-25") to 3500.0, d("2031-01-01") to 2500.0)
        assertNull(FeastDays.recovery(d("2030-12-28"), eaten, 1800.0, 1500.0))            // mid-season: not yet
        val r = FeastDays.recovery(d("2031-01-02"), eaten, 1800.0, 1500.0)!!
        assertEquals(5300.0, r.overKcal, 0.01)                                             // 900 + 1700 + 900 + 900 + 900
        assertEquals(200.0, r.cutKcal, 0.01)                                               // a gentle 200 to start
        assertEquals(1, r.dayNo); assertEquals(14, r.days)                                 // capped at two weeks
        val last = FeastDays.recovery(d("2031-01-15"), eaten, 1800.0, 1500.0)!!
        assertEquals(100.0, last.cutKcal, 0.01); assertEquals(75.0, last.extraBurnKcal, 0.01) // eased to half by the end
        assertNull(FeastDays.recovery(d("2031-01-16"), eaten, 1800.0, 1500.0))
        assertNull(FeastDays.recovery(d("2030-12-25"), eaten, 1800.0, 1500.0))            // never on the feast itself
    }

    @Test fun insulinKeepsTheCutSmall() {
        val r = FeastDays.recovery(d("2031-01-02"), emptyMap(), 1700.0, 1500.0, insulin = true)!!
        assertEquals(170.0, r.cutKcal, 0.01)
        assertEquals(150.0, FeastDays.recovery(d("2031-01-02"), emptyMap(), 1800.0, 1650.0)!!.cutKcal, 0.01)   // never below the floor
    }

    @Test fun recoveryNeverLastsMoreThanTwoWeeks() {
        val eaten = (listOf("2030-12-24", "2030-12-25", "2030-12-26", "2030-12-31", "2031-01-01")).associate { d(it) to 9000.0 }
        assertEquals(14, FeastDays.recovery(d("2031-01-02"), eaten, 1800.0, 1500.0)!!.days)
    }

    @Test fun oneFeastOnItsOwn() {
        val r = FeastDays.recovery(d("2030-12-01"), emptyMap(), 2000.0, 1500.0)!!           // St Andrew's Day, assumed 3,000
        assertEquals(1000.0, r.overKcal, 0.01); assertEquals(4, r.days)                    // 1000 / (350 × 0.75)
    }
}
