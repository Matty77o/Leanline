package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.net.LemyPointsCloud

class LemyPointsTest {
    private fun n(kcal: Double, protein: Double = 0.0, satFat: Double = 0.0, sugars: Double = 0.0, fibre: Double = 0.0, salt: Double = 0.0) =
        Nutrients(kcal = kcal, protein = protein, fat = satFat * 2, satFat = satFat, carbs = sugars, sugars = sugars, fibre = fibre, salt = salt)

    @Test fun sameCaloriesDifferentPoints() {
        // Fictional 250 kcal portions: a chocolate bar vs chicken and veg.
        val choc = LemyPoints.of(n(250.0, protein = 3.0, satFat = 9.0, sugars = 28.0, salt = 0.2))
        val chicken = LemyPoints.of(n(250.0, protein = 40.0, satFat = 1.0, sugars = 4.0, fibre = 5.0, salt = 0.6))
        assertTrue(choc > chicken + 5)
    }

    @Test fun creditsAreCapped() {
        // Pure protein can't go below half its calorie points.
        val shake = LemyPoints.of(n(120.0, protein = 30.0))
        assertEquals(120 / 33.0 * 0.5, shake, 1e-9)
        assertEquals(0.0, LemyPoints.of(n(0.0)), 1e-9)
        assertEquals(1, LemyPoints.shown(0.2, 50.0)) // anything with calories shows at least 1
    }

    @Test fun eatEnoughFirst() {
        assertEquals(LemyPoints.Verdict.EAT_ENOUGH, LemyPoints.dayVerdict(20.0, 900.0, 1200.0))
        assertEquals(LemyPoints.Verdict.GREAT, LemyPoints.dayVerdict(50.0, 1800.0, 1500.0))
        assertEquals(LemyPoints.Verdict.HIGH, LemyPoints.dayVerdict(80.0, 1800.0, 1500.0))
    }

    @Test fun communityChecks() {
        val ok = LemyPointsCloud.Recipe("u", "Example soup", "English", "lunch", 2, 20, emptyList(), "Sample", 0, 0, 0, false,
            listOf(LemyPointsCloud.Ingredient("Example lentils", 200.0, n(300.0, protein = 24.0, fibre = 11.0))))
        assertTrue(LemyPointsCloud.valid(ok))
        // Impossible nutrition (more than 100 g of protein per 100 g) is refused.
        assertFalse(LemyPointsCloud.valid(ok.copy(ingredients = listOf(LemyPointsCloud.Ingredient("Bad", 100.0, n(300.0, protein = 150.0))))))
        assertFalse(LemyPointsCloud.valid(ok.copy(ingredients = emptyList())))
        // Words are checked one by one, so ordinary phrases pass.
        assertTrue(LemyPointsCloud.textOk("Season the fish itself, then stir"))
        assertFalse(LemyPointsCloud.textOk("shit soup"))
    }

    @Test fun onlyHealthyMealsQualify() {
        assertTrue(LemyPoints.qualifies(n(250.0, protein = 30.0, fibre = 6.0)))
        assertFalse(LemyPoints.qualifies(n(600.0, protein = 20.0, satFat = 10.0, sugars = 20.0)))
        // Every built-in restaurant pick is within the limit.
        assertTrue(LemyPointsPlaces.picks.all { LemyPoints.qualifies(it.perServing) })
        assertTrue(LemyPointsPlaces.allowed("Pret"))
        assertFalse(LemyPointsPlaces.allowed("McDonald's"))
        assertFalse(LemyPointsPlaces.allowed("Domino's Pizza"))
        assertFalse(LemyPointsPlaces.allowed("Joe's Kebab House"))
    }

    @Test fun links() {
        val u = "123e4567-e89b-12d3-a456-426614174000"
        assertEquals(u, LemyPointsCloud.uidFrom(LemyPointsCloud.link(u)))
        assertEquals(u, LemyPointsCloud.uidFrom("lemy://recipe/$u"))
        assertEquals(null, LemyPointsCloud.uidFrom("5012345678900"))
    }
}
