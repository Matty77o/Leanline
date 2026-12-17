package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WeeklyPlanTest {
    @Test fun selectedActiveDaysReceiveBonusAndRestDaysBalanceIt() {
        val active = setOf(1, 3, 5)
        assertEquals(150.0, WeeklyPlan.adjustment(active, 150.0, 1), 1e-9)
        assertEquals(-100.0, WeeklyPlan.adjustment(active, 150.0, 2), 1e-9)
        val weekly = (1..7).sumOf { WeeklyPlan.adjustment(active, 150.0, it) }
        assertEquals(0.0, weekly, 1e-9)
    }

    @Test fun noPlanInvalidDaysAndAllSevenDaysMakeNoAdjustment() {
        assertEquals(0.0, WeeklyPlan.adjustment(emptySet(), 150.0, 1), 1e-9)
        assertEquals(0.0, WeeklyPlan.adjustment(setOf(1, 2, 3, 4, 5, 6, 7), 150.0, 1), 1e-9)
        assertEquals(0.0, WeeklyPlan.adjustment(setOf(0, 8), 150.0, 1), 1e-9)
        assertEquals(0.0, WeeklyPlan.adjustment(setOf(1, 2), -100.0, 1), 1e-9)
    }
}
