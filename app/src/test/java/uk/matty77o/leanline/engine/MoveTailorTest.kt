package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.MoveTailor.Level
import uk.matty77o.leanline.engine.MoveTailor.Prefer

class MoveTailorTest {
    private fun day(minute: Int = 15 * 60, meals: List<MoveTailor.Meal> = listOf(MoveTailor.Meal(8 * 60, 400.0), MoveTailor.Meal(12 * 60 + 30, 500.0)),
                    water: Int = 1500, units: Double = 0.0, caffeine: Double = 0.0, toilet: List<MoveTailor.Visit> = emptyList()) =
        MoveTailor.Today(minute, 2000.0, meals, water, 2000, units, caffeine, toilet)

    @Test fun ordinaryDayIsUntouched() {
        val p = MoveTailor.plan(day())
        assertEquals(Level.NORMAL, p.level); assertFalse(p.tailored); assertEquals(100, MoveTailor.steps(100, p))
    }

    @Test fun looseToiletTripsGoGentleNearTheLoo() {
        val t = listOf(MoveTailor.Visit(13 * 60, false, true, 7, null, 1), MoveTailor.Visit(14 * 60, false, true, 6, null, 1))
        val p = MoveTailor.plan(day(toilet = t))
        assertEquals(Level.GENTLE, p.level); assertEquals(Prefer.STAY_NEAR_LOO, p.prefer); assertEquals(60, MoveTailor.steps(100, p))
    }

    @Test fun lowWaterSendsYouForADrink() {
        val p = MoveTailor.plan(day(water = 200))
        assertEquals(Prefer.WATER, p.prefer); assertEquals(Level.NORMAL, p.level)
    }

    @Test fun darkWeeSendsYouForADrink() {
        val p = MoveTailor.plan(day(toilet = listOf(MoveTailor.Visit(14 * 60, true, false, null, 7, null))))
        assertEquals(Prefer.WATER, p.prefer)
    }

    @Test fun bigMealMeansAWalkAndNoJumping() {
        val p = MoveTailor.plan(day(meals = listOf(MoveTailor.Meal(8 * 60, 300.0), MoveTailor.Meal(14 * 60 + 30, 900.0))))
        assertEquals(Level.NO_JUMPING, p.level); assertEquals(Prefer.WALK_AFTER_MEAL, p.prefer)
    }

    @Test fun alcoholMeansNoJumping() {
        assertEquals(Level.NO_JUMPING, MoveTailor.plan(day(units = 2.5)).level)
        assertEquals(Level.GENTLE, MoveTailor.plan(day(units = 5.0)).level)
    }

    @Test fun notEatingGoesGentle() {
        val p = MoveTailor.plan(day(meals = emptyList()))
        assertEquals(Level.GENTLE, p.level)
    }

    @Test fun overCaloriesMeansMoreButGentleWins() {
        val over = listOf(MoveTailor.Meal(8 * 60, 900.0), MoveTailor.Meal(11 * 60, 1400.0))
        val p = MoveTailor.plan(day(meals = over))
        assertEquals(Level.MORE, p.level); assertEquals(150, MoveTailor.steps(100, p))
        val loose = listOf(MoveTailor.Visit(14 * 60, false, true, 7, null, 2))
        assertEquals(Level.GENTLE, MoveTailor.plan(day(meals = over, toilet = loose)).level)
    }

    @Test fun reasonsNeverNameAConditionAndStepsStaySensible() {
        val t = listOf(MoveTailor.Visit(13 * 60, false, true, 7, null, 2))
        val p = MoveTailor.plan(day(meals = emptyList(), water = 0, units = 6.0, toilet = t))
        assertTrue(p.reasons.size >= 3)
        assertTrue(p.reasons.none { Regex("(?i)diarr|dehydrat|infection|ibs|diabet").containsMatchIn(it) })
        assertTrue(MoveTailor.steps(10, p) >= 40)
    }

    @Test fun hourlyJobFollowsThePlan() {
        val water = MoveTailor.plan(day(water = 100))
        val (i, c) = uk.matty77o.leanline.move.MoveChallenges.pick(-1, water)
        assertEquals("Get a glass of water", c.title); assertEquals(1, i)
        val loo = MoveTailor.plan(day(toilet = listOf(MoveTailor.Visit(14 * 60, false, true, 7, null, 2))))
        repeat(50) { val (_, cc) = uk.matty77o.leanline.move.MoveChallenges.pick(-1, loo, kotlin.random.Random(it))
            assertFalse(cc.title.startsWith("Step outside") || cc.title.startsWith("Stairs")) }
    }
}
