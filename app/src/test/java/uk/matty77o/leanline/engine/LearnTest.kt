package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearnTest {
    private val monday = java.time.LocalDate.of(2030, 3, 4).toEpochDay()

    @Test fun nextFoodFollowsMealAndTime() {
        val h = mutableListOf<Learn.Eat>()
        for (d in 0 until 21) {
            h += Learn.Eat("porridge", monday + d, 7 * 60 + 30, "BREAKFAST")
            h += Learn.Eat("example coffee", monday + d, 7 * 60 + 40, "BREAKFAST")
            h += Learn.Eat("sandwich", monday + d, 12 * 60 + 30, "LUNCH")
        }
        val breakfast = Learn.nextFoods(h, monday + 21, 7 * 60 + 20, "BREAKFAST")
        assertEquals("porridge", breakfast.first().first)
        val lunch = Learn.nextFoods(h, monday + 21, 12 * 60 + 15, "LUNCH")
        assertEquals("sandwich", lunch.first().first)
        // After porridge, coffee is next (and porridge isn't suggested again).
        val after = Learn.nextFoods(h, monday + 21, 7 * 60 + 35, "BREAKFAST", setOf("porridge"))
        assertEquals("example coffee", after.first().first)
        assertTrue(after.none { it.first == "porridge" })
    }

    @Test fun recentHabitsWin() {
        val h = (0 until 30).map { Learn.Eat("old cereal", monday + it, 480, "BREAKFAST") } +
            (30 until 40).map { Learn.Eat("new yoghurt", monday + it, 480, "BREAKFAST") }
        assertEquals("new yoghurt", Learn.nextFoods(h, monday + 40, 480, "BREAKFAST").first().first)
    }

    @Test fun usualPortionIgnoresOneOffs() {
        val a = listOf(40.0, 45.0, 40.0, 42.0, 200.0, 40.0).mapIndexed { i, g -> Triple(g, monday + i, "BREAKFAST") }
        val p = Learn.usualPortion(a, monday + 6, "BREAKFAST")!!
        assertEquals(40.0, p.grams, 1e-9)
        assertEquals(6, p.times)
        assertNull(Learn.usualPortion(listOf(Triple(50.0, monday, "LUNCH")), monday, "LUNCH"))
    }

    @Test fun realBurnFindsTheTruth() {
        // Fictional: true burn 2,400 kcal; eats 1,900 a day; loses 500×7/7700 kg a week. Formula guesses 2,100.
        val rho = 7700.0
        val rnd = Random(4)
        val intake = (0L until 63L).associate { (monday + it) to 1900.0 + rnd.nextDouble(-150.0, 150.0) }
        val trend = (0L..63L).associate { (monday + it) to 95.0 - it * 500.0 / rho }
        val b = Learn.realBurn(2100.0, intake, trend, rho, monday, monday + 63)!!
        assertEquals(2400.0, b.kcal, 60.0)
        assertTrue(b.sd < 150)
        // Not enough data: nothing.
        assertNull(Learn.realBurn(2100.0, intake.filterKeys { it < monday + 7 }, trend, rho, monday, monday + 63))
    }

    @Test fun glucoseModelLearnsCarbs() {
        val rnd = Random(7)
        val meals = (0 until 40).map {
            val carbs = rnd.nextDouble(10.0, 90.0); val fibre = rnd.nextDouble(0.0, 10.0)
            Learn.Meal(carbs, carbs * 0.3, fibre, rnd.nextDouble(5.0, 30.0), rnd.nextDouble(5.0, 40.0), rnd.nextInt(7 * 60, 20 * 60),
                0.05 * carbs - 0.1 * fibre + 0.5 + rnd.nextDouble(-0.2, 0.2))
        }
        val m = Learn.glucoseModel(meals)
        assertNotNull(m)
        val low = m!!.predict(20.0, 6.0, 5.0, 15.0, 20.0, 13 * 60)
        val high = m.predict(80.0, 24.0, 5.0, 15.0, 20.0, 13 * 60)
        assertTrue(high > low + 2.0)
        assertTrue(m.rmse < 0.5)
        assertNull(Learn.glucoseModel(meals.take(5)))
    }
}
