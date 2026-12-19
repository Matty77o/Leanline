package uk.matty77o.leanline.lemy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LemyBrainTest {
    private fun t(vararg s: String) = s.map { ScreenText(it) }

    @Test fun readsKcalNextToNames() {
        val items = LemyBrain.menuItems(t(
            "Popular", "Big Tasty Meal", "£9.49 • 1,150 kcal", "Add",
            "Grilled Chicken Wrap", "£4.99", "420 kcal",
            "Fries (Medium)", "£1.99 · 337 kcal",
            "Chicken Salad · 260kcal"))
        assertEquals(listOf("Big Tasty Meal" to 1150, "Grilled Chicken Wrap" to 420, "Fries (Medium)" to 337, "Chicken Salad" to 260),
            items.map { it.name to it.kcal })
    }

    @Test fun neverInventsCalories() {
        assertTrue(LemyBrain.menuItems(t("Doner Kebab", "£8.50", "Chips", "£3.00")).isEmpty())
        assertNull(LemyBrain.takeaway("Just Eat", emptyList(), null))
    }

    @Test fun warnsWhenAnItemIsMoreThanWhatsLeft() {
        val s = DaySnapshot(2000.0, 1500.0, 200.0, 150.0, null, true)
        val line = LemyBrain.takeaway("Uber Eats", listOf(MenuItem("Mega Feast", 1650), MenuItem("Wrap", 420), MenuItem("Salad", 300)), s, Random(1))!!
        assertEquals(Mood.SURPRISED, line.mood)
        assertTrue(line.text.contains("Mega Feast is 1,650"))
        assertTrue(line.text.startsWith("Lightest ones I can see: Salad (300), Wrap (420)"))
    }

    @Test fun greetingMoodFollowsWhatsLeft() {
        assertEquals(Mood.SAD, LemyBrain.greeting("Deliveroo", DaySnapshot(2000.0, 2200.0, 200.0, 220.0, null, true), Random(1)).mood)
        assertEquals(Mood.WORRIED, LemyBrain.greeting("Deliveroo", DaySnapshot(2000.0, 1800.0, 200.0, 180.0, null, true), Random(1)).mood)
        assertEquals(Mood.PROUD, LemyBrain.greeting("Deliveroo", DaySnapshot(2000.0, 800.0, 200.0, 80.0, -0.6, true), Random(1)).mood)
        assertEquals(Mood.SLEEPY, LemyBrain.greeting("Deliveroo", DaySnapshot(2000.0, 800.0, 200.0, 80.0, null, false), Random(1)).mood)
    }

    @Test fun productNutrition() {
        val texts = t("Sainsbury's Greek Style Yogurt 500g", "£1.50", "Nutrition", "Typical values per 100g", "Energy", "556kJ", "133kcal", "Fat", "10g")
        assertEquals(133, LemyBrain.per100(texts))
        assertEquals("Sainsbury's Greek Style Yogurt 500g", LemyBrain.productTitle(texts))
        assertEquals("Greek Style Yogurt", LemyBrain.searchTerms("Sainsbury's Greek Style Yogurt 500g"))
    }

    @Test fun weeklyCheckIn() {
        val good = LemyBrain.weeklyCheckIn(1850.0, 1900.0, 7, -0.6, 9000.0)
        assertEquals(Mood.PROUD, good.mood)
        val patchy = LemyBrain.weeklyCheckIn(null, 1900.0, 2, null, null)
        assertTrue(patchy.text.contains("log every day"))
    }
}
