package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WeightedRateTest {
    @Test fun equalWeightsMatchOrdinarySlope() {
        val r = Trend.rate((0L..27L).map { WeighIn(it, 90.0 - 0.07 * it) })!!
        assertEquals(-0.07, r.kgPerDay, 1e-9)
        assertEquals(0.0, r.seKgPerDay, 1e-9)
    }

    @Test fun afterDinnerReadingTiltsTheRateLess() {
        val base = (0L..20L).map { WeighIn(it, 90.0 - 0.07 * it) }
        val heavyLast = base.dropLast(1) + WeighIn(20, 90.0 - 0.07 * 20 + 1.5, 1.0)
        val heavyLastLessReliable = base.dropLast(1) + WeighIn(20, 90.0 - 0.07 * 20 + 1.5, 0.5)
        val full = Trend.rate(heavyLast)!!.kgPerDay
        val half = Trend.rate(heavyLastLessReliable)!!.kgPerDay
        assertTrue(abs(half + 0.07) < abs(full + 0.07))
    }
}
