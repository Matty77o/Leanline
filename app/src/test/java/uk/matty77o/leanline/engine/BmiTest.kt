package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class BmiTest {
    @Test fun nhsBands() {
        assertEquals(Bmi.Band.UNDER, Bmi.band(18.4, false))
        assertEquals(Bmi.Band.HEALTHY, Bmi.band(24.9, false))
        assertEquals(Bmi.Band.OVER, Bmi.band(25.0, false))
        assertEquals(Bmi.Band.OBESE, Bmi.band(30.0, false))
        assertEquals(Bmi.Band.SEVERE, Bmi.band(40.0, false))
    }
    @Test fun lowerBands() {
        assertEquals(Bmi.Band.OVER, Bmi.band(23.0, true))
        assertEquals(Bmi.Band.OBESE, Bmi.band(27.5, true))
        assertEquals(Bmi.Band.OBESE, Bmi.band(41.0, true))
    }
    @Test fun maths() {
        assertEquals(24.69, Bmi.of(80.0, 180.0), 0.01)
        val r = Bmi.healthyKg(180.0, false)
        assertEquals(59.9, r.start, 0.1); assertEquals(80.7, r.endInclusive, 0.1)
    }
}
