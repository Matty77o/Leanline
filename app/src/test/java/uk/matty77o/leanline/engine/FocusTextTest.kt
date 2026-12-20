package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.lemy.DaySnapshot

class FocusTextTest {
    @Test fun lemyLeadsWithSugar() {
        val s = DaySnapshot(1600.0, 900.0, 180.0, 90.0, null, true, focus = "SUGARS", focusEaten = 12.0, focusTarget = 30.0)
        assertEquals("18 g sugar left", s.focusLeftText)
        assertEquals("6.0 g sugar over", s.copy(focusEaten = 36.0).focusLeftText)
        assertNull(s.copy(focus = "CALORIES").focusLeftText)
    }

    @Test fun fuelSplitNamesTheFocus() {
        assertEquals("≈22 g sugar", FuelBurn.text(TodayRings.Metric.SUGARS, 148.0, 0.4))
        assertNull(FuelBurn.text(TodayRings.Metric.PROTEIN, 148.0, 0.4))
    }

    @Test fun gramsToBurnRoundTrip() {
        val kcal = FuelBurn.kcalFor(TodayRings.Metric.SUGARS, 75.0, FuelBurn.CIRCUIT_SHARE)!!
        assertEquals(75.0, FuelBurn.carbG(kcal, FuelBurn.CIRCUIT_SHARE), 0.01)
        val fat = FuelBurn.kcalFor(TodayRings.Metric.FAT, 10.0, FuelBurn.CIRCUIT_SHARE)!!
        assertEquals(10.0, FuelBurn.fatG(fat, FuelBurn.CIRCUIT_SHARE), 0.01)
    }
}
