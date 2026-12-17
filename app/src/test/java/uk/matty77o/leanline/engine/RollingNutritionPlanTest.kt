package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class RollingNutritionPlanTest {
    @Test fun overAndUnderTargetBothCarryAsSignedBalances() {
        val balance = RollingNutritionPlan.outstandingBalance(listOf(
            RollingNutritionPlan.Amounts(kcal = -300.0, carbs = -20.0),
            RollingNutritionPlan.Amounts(kcal = 100.0, carbs = 5.0)
        ))
        assertEquals(-200.0, balance.kcal, 1e-9)
        assertEquals(-15.0, balance.carbs, 1e-9)
    }

    @Test fun balanceIsSpreadAcrossRemainingDays() {
        val share = RollingNutritionPlan.dailyAdjustment(
            RollingNutritionPlan.Amounts(kcal = -350.0, carbs = -21.0),
            5,
            RollingNutritionPlan.Amounts(kcal = 2000.0, carbs = 200.0)
        )
        assertEquals(-70.0, share.kcal, 1e-9)
        assertEquals(-4.2, share.carbs, 1e-9)
    }

    @Test fun positiveShortfallIncreasesFutureAllowance() {
        val share = RollingNutritionPlan.dailyAdjustment(
            RollingNutritionPlan.Amounts(kcal = 280.0, protein = 14.0),
            4,
            RollingNutritionPlan.Amounts(kcal = 2000.0, protein = 100.0)
        )
        assertEquals(70.0, share.kcal, 1e-9)
        assertEquals(3.5, share.protein, 1e-9)
    }

    @Test fun dailyChangesAreBoundedAndCannotDropBelowNinetyPercent() {
        val share = RollingNutritionPlan.dailyAdjustment(
            RollingNutritionPlan.Amounts(kcal = -5000.0, carbs = -1000.0),
            1,
            RollingNutritionPlan.Amounts(kcal = 2000.0, carbs = 180.0)
        )
        assertEquals(-200.0, share.kcal, 1e-9)
        assertEquals(-18.0, share.carbs, 1e-9)
    }

    @Test fun unusedBalanceIsNotDiscardedWhenWeeklyCapPreventsFullAdjustment() {
        val balance = RollingNutritionPlan.Amounts(kcal = -5000.0)
        val share = RollingNutritionPlan.dailyAdjustment(balance, 7, RollingNutritionPlan.Amounts(kcal = 2000.0))
        val remainder = RollingNutritionPlan.remaining(balance, share, 7)
        assertEquals(-4800.0, remainder.kcal, 1e-9)
    }
}
