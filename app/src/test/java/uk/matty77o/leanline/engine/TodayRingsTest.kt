package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.TodayRings.Amount
import uk.matty77o.leanline.engine.TodayRings.Metric

class TodayRingsTest {
    @Test fun roundTripAndDefaults() {
        val l = TodayRings.Layout(Metric.SUGARS, listOf(Metric.CARBS, Metric.PROTEIN), listOf(Metric.CALORIES, Metric.WATER, Metric.FIBRE))
        assertEquals(l, TodayRings.decode(l.encode()))
        assertEquals(TodayRings.DEFAULT, TodayRings.decode(null))
        assertEquals(TodayRings.DEFAULT, TodayRings.decode("rubbish"))
    }
    @Test fun limitsShowLeftOrOver() {
        assertEquals("12", TodayRings.centre(Metric.SUGARS, Amount(18.0, 30.0)))
        assertEquals("g sugar left", TodayRings.caption(Metric.SUGARS, Amount(18.0, 30.0)))
        assertEquals("g sugar over", TodayRings.caption(Metric.SUGARS, Amount(40.0, 30.0)))
        assertTrue(TodayRings.over(Metric.SUGARS, Amount(40.0, 30.0)))
        assertEquals("kcal left", TodayRings.caption(Metric.CALORIES, Amount(500.0, 1800.0)))
    }
    @Test fun goalsShowProgress() {
        assertEquals("96", TodayRings.centre(Metric.PROTEIN, Amount(96.0, 124.0)))
        assertEquals("of 124 g", TodayRings.caption(Metric.PROTEIN, Amount(96.0, 124.0)))
        assertEquals("1.75", TodayRings.centre(Metric.WATER, Amount(1750.0, 2000.0)))
    }
}
