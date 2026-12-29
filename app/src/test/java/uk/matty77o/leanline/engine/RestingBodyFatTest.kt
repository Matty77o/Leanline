package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class RestingBodyFatTest {
    private val base = Body(Sex.MALE, 36, 178.0, 92.0, bodyFatPct = 28.0)

    @Test fun scaleReadingsDontChangeResting() =
        assertEquals(Energy.bmrMifflin(base), Energy.resting(base), 1e-9)

    @Test fun measuredBodyFatAveragesWithKatch() {
        val b = base.copy(bodyFatMeasured = true)
        val katch = 370.0 + 21.6 * 92.0 * 0.72
        assertEquals((Energy.bmrMifflin(b) + katch) / 2, Energy.resting(b), 1e-9)
    }

    @Test fun sillyValuesAreIgnored() {
        val b = base.copy(bodyFatPct = 80.0, bodyFatMeasured = true)
        assertEquals(Energy.bmrMifflin(b), Energy.resting(b), 1e-9)
    }
}
