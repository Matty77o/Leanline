package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporaryWeightTest {
    @Test fun morningReadingBeforeEatingIsClean() {
        val r = TemporaryWeight.estimate(77.4, 7 * 60, 0.0, 0.0, null, null, 0, 0.0, 0.0)
        assertEquals(0.0, r.temporaryKg, 0.0001)
        assertEquals(77.4, r.morningEquivalentKg, 0.0001)
    }

    @Test fun afternoonReadingTakesOffFoodAndDrinkStillInside() {
        // Breakfast and lunch 900 g, drinks 1,200 ml since 08:00; two wees, weighed at 15:00
        val r = TemporaryWeight.estimate(78.6, 15 * 60, 900.0, 1200.0, 8 * 60, null, 2, 0.0, 0.0)
        // 2,100 in − 500 wee − 7 h × 35 g breathing = 1,355 g
        assertEquals(1.355, r.temporaryKg, 0.01)
        assertEquals(77.245, r.morningEquivalentKg, 0.01)
    }

    @Test fun neverTakesOffMoreThanWasEaten() {
        val r = TemporaryWeight.estimate(77.0, 20 * 60, 200.0, 0.0, 8 * 60, 2000.0, 6, 300.0, 0.0)
        assertTrue(r.temporaryKg >= 0.0)
    }
}
