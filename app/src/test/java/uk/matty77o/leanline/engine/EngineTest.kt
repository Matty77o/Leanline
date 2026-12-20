package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val body = Body(Sex.MALE, 35, 180.0, 77.4)
    private val meta = Metabolic(Sex.MALE, 35, 180.0, ActivityLevel.MOSTLY_SITTING, 6000, 1400.0)
    private val eps = 1e-6

    // ---------- resting / expenditure ----------
    @Test fun mifflinMale() = assertEquals(1729.0, Energy.bmrMifflin(body), eps)

    @Test fun mifflinFemale() =
        assertEquals(10 * 65.0 + 6.25 * 165 - 5 * 30 - 161, Energy.bmrMifflin(Body(Sex.FEMALE, 30, 165.0, 65.0)), eps)

    @Test fun sleepIsNotAddedOnTopOfResting() {
        val base = DayInput(body, ActivityLevel.MIXED, 8000, 6000, null, emptyList(), 120.0, 180.0, 60.0)
        val withSleep = base.copy(sleepHours = 8.0)
        val a = Expenditure.day(base); val b = Expenditure.day(withSleep)
        assertEquals(a.total, b.total, eps)
        val sleep = b.components.first { it.label == Expenditure.SLEEP }
        assertEquals(Basis.INCLUDED, sleep.basis)
        assertEquals(1729.0 / 3.0, sleep.kcal, eps) // 8 h = one third of resting
    }

    @Test fun walkLoggedAsExerciseIsNotCountedTwiceWithSteps() {
        val walk = ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 45.0)
        val noEx = DayInput(body, ActivityLevel.MIXED, 9000, 6000, 7.5, emptyList(), 100.0, 150.0, 50.0)
        val withWalk = noEx.copy(exercises = listOf(walk))
        assertEquals(Expenditure.day(noEx).total, Expenditure.day(withWalk).total, eps)
        val cycle = ExerciseInput(ExerciseType.CYCLING, Intensity.MODERATE, 45.0)
        val withCycle = noEx.copy(exercises = listOf(cycle))
        val expectedNet = 6.8 * 77.4 * 0.75 - 1729.0 / 1440.0 * 45.0
        assertEquals(Expenditure.day(noEx).total + expectedNet, Expenditure.day(withCycle).total, 1e-3)
    }

    @Test fun exerciseNetExcludesRestingDuringSession() {
        val r = Exercise.evaluate(body, ExerciseInput(ExerciseType.CYCLING, Intensity.MODERATE, 60.0))
        assertEquals(6.8 * 77.4, r.grossKcal, eps)
        assertEquals(6.8 * 77.4 - 1729.0 / 24.0, r.netKcal, eps)
    }

    @Test fun exerciseClaimPlausibility() {
        val high = Exercise.evaluate(body, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 30.0, claimedKcal = 900.0))
        assertEquals(ClaimVerdict.HIGH, high.check!!.verdict)
        val ok = Exercise.evaluate(body, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 30.0, claimedKcal = 100.0))
        assertEquals(ClaimVerdict.PLAUSIBLE, ok.check!!.verdict)
    }

    @Test fun activeCaloriesFromAppsAreNotFlaggedLow() {
        // 43 min walk, app reports 142 active kcal: reasonable once compared with ACTIVE rather than total energy
        val r = Exercise.evaluate(body, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 43.0, claimedKcal = 142.0, claimedIsActive = true))
        assertEquals(ClaimVerdict.PLAUSIBLE, r.check!!.verdict)
        val low = Exercise.evaluate(body, ExerciseInput(ExerciseType.WEIGHTS, Intensity.MODERATE, 60.0, claimedKcal = 40.0))
        assertEquals(ClaimVerdict.LOW, low.check!!.verdict)
    }

    @Test fun usingActiveClaimAddsItAsNet() {
        val r = Exercise.evaluate(body, ExerciseInput(ExerciseType.CYCLING, Intensity.MODERATE, 60.0, claimedKcal = 400.0, useClaimed = true, claimedIsActive = true))
        assertEquals(400.0, r.netKcal, 1e-9)
        val t = Exercise.evaluate(body, ExerciseInput(ExerciseType.CYCLING, Intensity.MODERATE, 60.0, claimedKcal = 400.0, useClaimed = true, claimedIsActive = false))
        assertEquals(400.0 - 1729.0 / 24.0, t.netKcal, 1e-9)
    }

    @Test fun gpsSpeedGivesSensibleMets() {
        assertEquals(1.0 + 0.1 * 5000.0 / 60.0 / 3.5, Gait.met(5.0), 1e-9)   // ~3.4 MET brisk-ish walk
        assertTrue(Gait.met(10.0) > Gait.met(7.9) * 1.5)                       // running equation kicks in
    }

    @Test fun calibratedStrideChangesDistance() {
        val b = body.copy(strideM = 0.80)
        assertEquals(8.0, Energy.stepsToKm(10000, b), 1e-9)
    }

    @Test fun thermicEffectFavoursProtein() {
        assertEquals(100.0, Energy.thermicEffect(100.0, 0.0, 0.0), eps)
        assertEquals(30.0, Energy.thermicEffect(0.0, 100.0, 0.0), eps)
        assertEquals(18.0, Energy.thermicEffect(0.0, 0.0, 100.0), eps)
    }

    @Test fun totalIsSumOfCountedComponents() {
        val d = DayInput(body, ActivityLevel.MIXED, 10000, 6000, 8.0,
            listOf(ExerciseInput(ExerciseType.WEIGHTS, Intensity.MODERATE, 40.0)), 130.0, 170.0, 55.0)
        val e = Expenditure.day(d)
        assertEquals(e.components.filter { it.addsToTotal }.sumOf { it.kcal }, e.total, eps)
        assertTrue(e.components.any { !it.addsToTotal })
    }

    // ---------- nutrition ----------
    @Test fun atwaterUkFactors() {
        val n = Nutrients(kcal = 220.0, protein = 10.0, fat = 10.0, carbs = 20.0, fibre = 5.0)
        assertEquals(220.0, Nutrition.atwaterKcal(n), eps)
        assertTrue(Nutrition.check(n).ok)
    }

    @Test fun polyolsUse2Point4() {
        val n = Nutrients(carbs = 50.0, polyols = 40.0)
        assertEquals(4.0 * 10 + 2.4 * 40, Nutrition.atwaterKcal(n), eps)
    }

    @Test fun inconsistentLabelIsFlagged() =
        assertTrue(!Nutrition.check(Nutrients(kcal = 100.0, protein = 20.0, fat = 20.0, carbs = 30.0)).ok)

    @Test fun impossibleLabelsDetected() {
        val bad = Nutrients(kcal = 100.0, carbs = 5.0, sugars = 10.0, fat = 1.0, satFat = 3.0)
        assertEquals(2, Nutrition.impossibilities(bad).size)
    }

    @Test fun quantityScaling() {
        val per100 = Nutrients(kcal = 380.0, protein = 8.0, carbs = 70.0, salt = 1.2)
        val n = Nutrition.forQuantity(per100, 45.0)
        assertEquals(171.0, n.kcal, eps); assertEquals(3.6, n.protein, eps); assertEquals(0.54, n.salt, eps)
        assertEquals(171.0 * 4.184, n.kj, eps)
    }

    @Test fun sodiumToSalt() = assertEquals(1.0, Nutrition.saltFromSodium(0.4), eps)

    // ---------- targets ----------
    @Test fun macrosReconcileWithCalories() {
        val t = TargetCalculator.compute(meta, 77.4, 70.0, 0.5)
        assertEquals(t.kcal, t.reconciledKcal, 1e-6)
        assertEquals(1.6 * 77.4, t.protein, eps)
        assertTrue(t.kcal >= 1500.0)
        assertTrue(t.deficitKcal <= 0.25 * t.maintenanceKcal + eps)
    }

    @Test fun aggressiveGoalIsCapped() {
        val t = TargetCalculator.compute(meta, 77.4, 70.0, 2.0)
        assertEquals(0.25 * t.maintenanceKcal, t.deficitKcal, 1e-6)
        assertTrue(t.plannedKgPerWeek < 2.0)
    }

    @Test fun atTargetMeansMaintenance() {
        val t = TargetCalculator.compute(meta, 69.5, 70.0, 0.5)
        assertEquals(0.0, t.deficitKcal, eps); assertEquals(t.maintenanceKcal, t.kcal, eps)
    }

    @Test fun overrideKcalStillReconciles() {
        val t = TargetCalculator.compute(meta, 77.4, 70.0, 0.5, overrides = Overrides(kcal = 1900.0))
        assertEquals(1900.0, t.kcal, eps); assertEquals(1900.0, t.reconciledKcal, 1e-6)
    }

    @Test fun activeDayRaisesBudgetWithoutChangingDeficit() {
        val base = TargetCalculator.compute(meta, 77.4, 70.0, 0.5)
        val active = TargetCalculator.compute(meta, 77.4, 70.0, 0.5, activityAdjustKcal = 300.0)
        assertEquals(base.kcal + 300.0, active.kcal, 1e-9)
        assertEquals(base.deficitKcal, active.deficitKcal, 1e-9)
        assertEquals(active.kcal, active.reconciledKcal, 1e-6)
        val lazy = TargetCalculator.compute(meta, 77.4, 70.0, 0.5, activityAdjustKcal = -5000.0)
        assertEquals(1500.0, lazy.kcal, 1e-9)
    }

    @Test fun manualOverrideIgnoresActivityAdjustment() {
        val t = TargetCalculator.compute(meta, 77.4, 70.0, 0.5, overrides = Overrides(kcal = 1800.0), activityAdjustKcal = 400.0)
        assertEquals(1800.0, t.kcal, 1e-9)
    }

    // ---------- meal allocation ----------
    private val daily = MacroSet(2000.0, 120.0, 65.0, 220.0, 80.0)

    @Test fun plannedMealsSumToDaily() {
        val b = MealPlanner.allocate(daily, Meal.entries.associateWith { it.defaultShare }, emptyMap())
        assertEquals(2000.0, b.sumOf { it.planned.kcal }, eps)
        assertEquals(2000.0, b.sumOf { it.adjusted.kcal }, eps)
        assertEquals(120.0, b.sumOf { it.adjusted.protein }, eps)
    }

    @Test fun bigBreakfastShrinksLaterMealsButDayStillAddsUp() {
        val eaten = mapOf(Meal.BREAKFAST to MacroSet(800.0, 30.0, 30.0, 90.0, 20.0))
        val b = MealPlanner.allocate(daily, Meal.entries.associateWith { it.defaultShare }, eaten)
        assertEquals(2000.0, b.sumOf { it.adjusted.kcal }, eps)
        val lunch = b.first { it.meal == Meal.LUNCH }
        assertEquals(1200.0 * 0.35 / 0.75, lunch.adjusted.kcal, eps)
        assertTrue(lunch.adjusted.kcal < lunch.planned.kcal)
    }

    @Test fun overTargetGivesZeroNotNegative() {
        val eaten = mapOf(Meal.BREAKFAST to MacroSet(2500.0, 50.0, 100.0, 300.0, 50.0))
        val b = MealPlanner.allocate(daily, Meal.entries.associateWith { it.defaultShare }, eaten)
        assertTrue(b.filter { it.meal != Meal.BREAKFAST }.all { it.adjusted.kcal == 0.0 })
    }

    // ---------- trend & prediction ----------
    @Test fun flatWeightsGiveFlatTrend() {
        val t = Trend.smooth((0L..20L).map { WeighIn(it, 77.0) })
        assertEquals(77.0, t.last().trend, eps)
    }

    @Test fun gapCompoundsSmoothing() {
        val t = Trend.smooth(listOf(WeighIn(0, 80.0), WeighIn(10, 78.0)))
        val a = 1 - Math.pow(0.9, 10.0)
        assertEquals(80.0 + a * (78.0 - 80.0), t.last().trend, eps)
    }

    @Test fun earlyTrendIsNotStuckOnFirstReadingAndAfterEatingCountsLess() {
        // Example data: a morning start, an after-eating reading (corrected) and a lower morning reading.
        val t = Trend.smooth(listOf(WeighIn(0, 80.0), WeighIn(3, 80.23, 0.5), WeighIn(4, 79.4)))
        assertTrue(t.last().trend < 79.9)
        assertTrue(t.last().trend > 79.4)   // still smoothed, not just the latest reading
    }

    @Test fun regressionRecoversSlope() {
        val r = Trend.rate((0L..27L).map { WeighIn(it, 80.0 - 0.1 * it) })!!
        assertEquals(-0.1, r.kgPerDay, 1e-9); assertEquals(0.0, r.seKgPerDay, 1e-9)
    }

    @Test fun energyDensityIsNotFixed7700AndFallsWhenLeaner() {
        val high = BodyComposition.energyDensity(30.0)
        val low = BodyComposition.energyDensity(10.0)
        assertTrue(high > low)
        assertTrue(high < BodyComposition.FAT_KCAL_PER_KG && low > BodyComposition.LEAN_KCAL_PER_KG)
    }

    @Test fun lossSlowsOverTime() {
        val s = Predictor.simulate(meta, 77.4, 70.0, 0.6, "x")
        assertNotNull(s.daysToTarget)
        val firstWeek = s.curve[0].second - s.curve[1].second
        val lastWeekIdx = s.curve.size - 3
        val lateWeek = s.curve[lastWeekIdx].second - s.curve[lastWeekIdx + 1].second
        assertTrue(lateWeek < firstWeek)
    }

    @Test fun fasterRateReachesTargetSooner() {
        val slow = Predictor.simulate(meta, 77.4, 70.0, 0.4, "a").daysToTarget!!
        val fast = Predictor.simulate(meta, 77.4, 70.0, 0.7, "b").daysToTarget!!
        assertTrue(fast < slow)
    }

    @Test fun gainingNeverReachesTarget() = assertNull(Predictor.simulate(meta, 77.4, 70.0, -0.1, "g").daysToTarget)

    @Test fun observedTrendUsedWhenEnoughData() {
        val r = Trend.rate((0L..20L).map { WeighIn(it, 78.0 - 0.08 * it) })
        val p = Predictor.predict(meta, 76.4, 70.0, r, 0.5, "plan")
        assertEquals(0.56, p.weeklyLossKg, 1e-9)
        assertTrue(p.basis.startsWith("Your actual"))
    }

    @Test fun fatLossIsOnlyPartOfTrendLossAndIgnoresDailyNoise() {
        val pts = listOf(TrendPoint(0, 78.0, 78.0), TrendPoint(30, 76.5, 75.6))
        val w = WeightAnalysis.explain(78.0, pts, meta)!!
        assertEquals(2.4, w.trendLostKg, 1e-9)
        assertTrue(w.estFatLostKg < w.trendLostKg && w.estFatLostKg > 0)
        assertEquals(0.9, w.shortTermKg, 1e-9)
        assertEquals(w.trendLostKg, w.estFatLostKg + w.estLeanLostKg, 1e-9)
    }
}
