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

    @Test fun uberEatsItemPageWithOptionRowsAsOneLine() {
        val texts = t("Onion Rings", "£4.39", "Classic golden onion rings.", "Show more",
            "Choose your Onion Rings", "Required", "Choose 1",
            "6 Onion Rings, 224 kcal", "9 Onion Rings, +£0.80, 337 kcal", "20 Onion Rings, +£2.50, 749 kcal",
            "Allergy requests", "Add 1 to basket • £4.39")
        val page = LemyBrain.itemPage(texts)!!
        assertEquals("Onion Rings", page.title)
        assertEquals(listOf(224, 337, 749), page.options.map { it.kcal })
        val line = LemyBrain.itemLine(page, DaySnapshot(2000.0, 1300.0, 200.0, 120.0, null, true))
        assertTrue(line.text, line.text.startsWith("Onion Rings: 6 = 224 kcal, 9 = 337 kcal, 20 = 749 kcal."))
        assertTrue(line.text, line.text.contains("32% of what you've got left (700 kcal)"))
    }

    @Test fun uberEatsItemPageWithSeparateNodes() {
        val texts = t("Onion Rings", "£4.39", "Choose your Onion Rings", "Required", "Choose 1",
            "6 Onion Rings", "224 kcal", "9 Onion Rings", "+£0.80", "337 kcal", "20 Onion Rings", "+£2.50", "749 kcal",
            "Add 1 to basket • £4.39")
        assertEquals(listOf("6 Onion Rings" to 224, "9 Onion Rings" to 337, "20 Onion Rings" to 749),
            LemyBrain.itemPage(texts)!!.options.map { it.name to it.kcal })
    }

    @Test fun menuListIsNotAnItemPage() {
        assertNull(LemyBrain.itemPage(t("Big Tasty Meal", "£9.49 • 1,150 kcal", "Wrap", "420 kcal")))
    }
}
