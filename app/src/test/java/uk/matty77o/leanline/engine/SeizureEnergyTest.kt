package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeizureEnergyTest {
    @Test fun twoMinutesAtSeventyFiveKilos() {
        val e = SeizureEnergy.estimate(120, true, 75.0)!!
        assertEquals(12.5, e.kcal.low, 1e-6); assertEquals(27.5, e.kcal.high, 1e-6)
        assertEquals("2–7 g", SeizureEnergy.text(e.carbsG, "g"))
        assertEquals("0–1 g", SeizureEnergy.text(e.fatG, "g"))
    }
    @Test fun noFigureWithoutEnoughToGoOn() {
        assertNull(SeizureEnergy.estimate(null, true, 75.0))
        assertNull(SeizureEnergy.estimate(120, false, 75.0))
        assertNull(SeizureEnergy.estimate(120, null, 75.0))
        assertNull(SeizureEnergy.estimate(120, true, null))
        assertNull(SeizureEnergy.estimate(SeizureEnergy.MAX_SEC + 1, true, 75.0))
    }
    @Test fun durations() {
        assertNull(SeizureEnergy.seconds("", "")); assertNull(SeizureEnergy.seconds("0", "0"))
        assertEquals(150, SeizureEnergy.seconds("2", "30")); assertEquals(45, SeizureEnergy.seconds("", "45"))
        assertEquals("2 min 30 sec", SeizureEnergy.duration(150)); assertEquals("length not known", SeizureEnergy.duration(null))
    }
    @Test fun glucoseWindows() {
        val t = 10_000_000_000L; val m = 60_000L
        fun r(min: Int, v: Double) = SeizureEnergy.Reading(t + min * m, v)
        val g = SeizureEnergy.glucoseAround(t, listOf(r(-130, 2.0), r(-60, 3.4), r(-5, 4.1), r(30, 9.2), r(130, 15.0)))
        assertEquals(SeizureEnergy.GlucoseAround(4.1, 3.4, 9.2), g)
        assertEquals(SeizureEnergy.GlucoseAround(null, null, null), SeizureEnergy.glucoseAround(t, emptyList()))
    }
}
