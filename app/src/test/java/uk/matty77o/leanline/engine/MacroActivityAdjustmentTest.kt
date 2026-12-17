package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroActivityAdjustmentTest {
    private val base = Targets(
        kcal = 2000.0, protein = 140.0, fat = 65.0, satFat = 20.0,
        carbs = 198.75, sugars = 70.0, fibre = 30.0, salt = 6.0,
        maintenanceKcal = 2400.0, deficitKcal = 400.0, plannedKgPerWeek = 0.35,
        notes = emptyList()
    )

    @Test fun activeDayAddsCarbohydrateWithoutChangingProteinOrFat() {
        val active = TargetCalculator.withActivityAdjustment(base, 200.0)
        assertEquals(2200.0, active.kcal, 1e-9)
        assertEquals(140.0, active.protein, 1e-9)
        assertEquals(65.0, active.fat, 1e-9)
        assertEquals(248.75, active.carbs, 1e-9)
        assertEquals(active.kcal, active.reconciledKcal, 1e-9)
    }

    @Test fun restDayReducesCarbohydrateAndNeverMakesItNegative() {
        val rest = TargetCalculator.withActivityAdjustment(base, -120.0)
        assertEquals(1880.0, rest.kcal, 1e-9)
        assertEquals(140.0, rest.protein, 1e-9)
        assertEquals(65.0, rest.fat, 1e-9)
        assertEquals(168.75, rest.carbs, 1e-9)
        assertEquals(rest.kcal, rest.reconciledKcal, 1e-9)
        val clamped = TargetCalculator.withActivityAdjustment(base, -5000.0)
        assertEquals(0.0, clamped.carbs, 1e-9)
        assertTrue(clamped.kcal >= 4 * clamped.protein + 9 * clamped.fat + 2 * clamped.fibre)
    }

    @Test fun balancedWeeklyAdjustmentsPreserveWeeklyMacroTotals() {
        val active = TargetCalculator.withActivityAdjustment(base, 150.0)
        val rest = TargetCalculator.withActivityAdjustment(base, -60.0)
        // Two active days (+300 kcal) and five rest days (-300 kcal) balance the week.
        assertEquals(0.0, 2 * active.kcal + 5 * rest.kcal - 7 * base.kcal, 1e-9)
        assertEquals(7 * base.protein, 2 * active.protein + 5 * rest.protein, 1e-9)
        assertEquals(7 * base.fat, 2 * active.fat + 5 * rest.fat, 1e-9)
        assertEquals(7 * base.carbs, 2 * active.carbs + 5 * rest.carbs, 1e-9)
    }

    @Test fun zeroOrInvalidAdjustmentLeavesBaseTargetsUntouched() {
        assertEquals(base, TargetCalculator.withActivityAdjustment(base, 0.0))
        assertEquals(base, TargetCalculator.withActivityAdjustment(base, Double.NaN))
    }
}
