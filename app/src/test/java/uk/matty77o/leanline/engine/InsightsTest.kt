package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private val base = BalanceInputs(24.0, 2000.0, 1500.0, 1800.0, 6, 200.0, 0.0, 200.0, 200.0, 6.0, 6.0, -500.0, 16.0)

    @Test fun factorsAlwaysSumToTheScaleChange() {
        val f = ScaleChange.explain(-0.4, base)
        assertEquals(-0.4, f.mapNotNull { it.kg }.sum(), 1e-9)
        val fat = f.first { it.kind == "fat" }
        assertTrue(fat.kg!! < 0 && fat.kg!! > -0.2)            // one day's 500 kcal deficit is under 0.1 kg of tissue
    }

    @Test fun bigCarbDayShowsGlycogenWater() {
        val f = ScaleChange.explain(0.8, base.copy(carbsG = 400.0))
        val gly = f.first { it.label.startsWith("More carbs") }
        assertEquals(200 * 0.5 * 4 / 1000.0, gly.kg!!, 1e-9)
    }

    @Test fun unrecordedUrineUsesTypicalVolume() {
        val f = ScaleChange.explain(0.0, base.copy(urineMlRecorded = null))
        assertEquals(-6 * 0.25, f.first { it.label == "Wee" }.kg!!, 1e-9)
        assertNull(ScaleChange.explain(0.0, base.copy(urineMlRecorded = null, urineVisits = 0)).first { it.label == "Wee" }.kg)
    }

    @Test fun overSeveralDaysComparesTheTwoWeighInsInstead() {
        // 16/12 09:30 77.40 (empty) -> 19/12 15:10 78.10 with ~0.47 kg of food in, small surplus
        val i = base.copy(hours = 77.7, drinksMl = 6000.0, foodGrams = 5400.0, energyBalanceKcal = 302.0, fatKg = 20.0,
            carbsG = 200.0, usualCarbsG = 200.0, transitStartKg = 0.0, transitEndKg = 0.47)
        val f = ScaleChange.explain(0.70, i)
        assertEquals(0.70, f.mapNotNull { it.kg }.sum(), 1e-9)
        assertTrue(f.none { it.label == "Food and drink taken in" })
        assertEquals(0.47, f.first { it.label == "Food and drink still in you" }.kg!!, 1e-9)
        f.forEach { assertTrue("${it.label} ${it.kg}", kotlin.math.abs(it.kg ?: 0.0) < 1.0) }
    }

    @Test fun sweatScalesWithIntensity() {
        assertEquals(200.0, Sweat.estimateMl(30.0, Intensity.MODERATE), 1e-9)
        assertTrue(Sweat.estimateMl(60.0, Intensity.VIGOROUS) > Sweat.estimateMl(60.0, Intensity.LOW))
    }

    private fun day(d: Long, kin: Double?, out: Double, steps: Int?, trend: Double?, night: Int = 0, eve: Int = 0) =
        DaySummary(d, kin, out, 120.0, 60.0, 20.0, 200.0, 60.0, 25.0, 5.0, 1500, eve, steps, 7.0, 0.0, 6, 1, night, null, trend)

    @Test fun reportsIgnoreIncompleteDays() {
        val s = Reports.summarise(listOf(day(1, 1800.0, 2300.0, 8000, 77.0), day(2, 300.0, 2300.0, 9000, 76.8), day(3, 2000.0, 2400.0, null, 76.6)))
        assertEquals(2, s.loggedDays)
        assertEquals(1900.0, s.avgIn!!, 1e-9)
        assertEquals(-450.0, s.avgBalance!!, 1e-9)
        assertEquals(8500.0, s.avgSteps!!, 1e-9)
        assertEquals(-0.4, s.trendChangeKg!!, 1e-9)
    }

    @Test fun correlationNeedsEnoughData() {
        assertNull(Reports.pearson(listOf(1.0, 2.0), listOf(1.0, 2.0)))
        val xs = (1..10).map { it.toDouble() }
        assertEquals(1.0, Reports.pearson(xs, xs.map { it * 2 })!!, 1e-9)
    }

    @Test fun plateauDetected() {
        val flat = Trend.rate((0L..27L).map { WeighIn(it, 77.0 + if (it % 2 == 0L) 0.1 else -0.1) })
        assertNotNull(Plateau.check(flat, 0.5))
        val losing = Trend.rate((0L..27L).map { WeighIn(it, 78.0 - 0.07 * it) })
        assertNull(Plateau.check(losing, 0.5))
    }

    @Test fun recipeRecalculates() {
        val oats = Nutrients(kcal = 380.0, protein = 13.0, carbs = 60.0, fat = 8.0)
        val milk = Nutrients(kcal = 50.0, protein = 3.5, carbs = 5.0, fat = 1.8)
        val t = Recipes.total(listOf(oats to 50.0, milk to 250.0))
        assertEquals(190.0 + 125.0, t.kcal, 1e-9)
        val t2 = Recipes.total(listOf(oats to 100.0, milk to 250.0))
        assertEquals(380.0 + 125.0, t2.kcal, 1e-9)
    }

    @Test fun milestonesEachWholeKg() {
        val m = Milestones.reached(78.6, listOf(TrendPoint(1, 78.0, 78.0), TrendPoint(10, 77.0, 77.5), TrendPoint(20, 76.0, 76.4)))
        assertEquals(listOf(1 to 10L, 2 to 20L), m)
    }
}
