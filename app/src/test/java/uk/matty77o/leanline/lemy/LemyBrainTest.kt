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
        val line = LemyBrain.takeaway("Uber Eats", listOf(MenuItem("Mega Feast", 1650), MenuItem("Wrap", 420), MenuItem("Salad", 300)), s, Random(1), 12 * 60)!!
        assertEquals(Mood.SURPRISED, line.mood)
        assertTrue(line.text.contains("Mega Feast is 1,650"))
        // What fits what's left, most filling first.
        assertTrue(line.text, line.text.startsWith("Fits your 500 kcal left: Wrap (420), Salad (300)."))
        // Without today's numbers it falls back to the lightest.
        assertTrue(LemyBrain.takeaway("Uber Eats", listOf(MenuItem("Mega Feast", 1650), MenuItem("Wrap", 420), MenuItem("Salad", 300)), null, Random(1), 12 * 60)!!
            .text.startsWith("Lightest ones I can see: Salad (300), Wrap (420)"))
    }

    @Test fun suggestsAMainAndSideThatFit() {
        val s = DaySnapshot(2000.0, 1300.0, 200.0, 150.0, null, true, focus = "SUGARS", focusEaten = 10.0, focusTarget = 30.0)
        val line = LemyBrain.takeaway("Uber Eats", listOf(MenuItem("Chicken Burger", 540), MenuItem("Fries", 230), MenuItem("Side Salad", 90), MenuItem("Chocolate Milkshake", 480)), s, Random(1), 22 * 60)!!
        assertTrue(line.text, line.text.contains("Or Chicken Burger with Side Salad = 630."))
        assertTrue(line.text.contains("Give the Chocolate Milkshake a miss"))
        assertTrue(line.text.contains("It's late"))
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

    @Test fun justEatBurgerPageIgnoresBadges() {
        val texts = t("NEW The Wagyu", "£11.99", "Buy 1, get 1 free", "Highly rated", "#2 best seller", "1139 kcal",
            "Deliciously juicy wagyu beef topped with rocket", "Read more", "Contact restaurant",
            "Add", "Optional", "Select up to 3", "Add Wagyu Patty", "+ £4.00", "Add Oak-Smoked Cheese", "+ £0.85",
            "1×", "Add", "£11.99")
        val page = LemyBrain.itemPage(texts)!!
        assertEquals("The Wagyu", page.title)
        assertEquals(1139, page.kcal)
        assertTrue(page.options.isEmpty())
        val line = LemyBrain.itemLine(page, DaySnapshot(2000.0, 400.0, 200.0, 40.0, null, true))
        assertTrue(line.text, line.text.startsWith("The Wagyu: 1,139 kcal."))
        assertEquals(Mood.SURPRISED, line.mood)
    }

    @Test fun multipackShowsPerItemAndTotal() {
        val texts = t("Search for an item", "Sausage Roll (multipack)", "£4.80", "1446 kJ/347 kcal • 4 servings",
            "Sausage Roll (multipack)", "£4.80", "A multipack containing four of the nation's favourite Sausage Roll.",
            "0% vol • 1446 kJ/347 kcal • 4 servings", "Add", "£4.80")
        val page = LemyBrain.itemPage(texts)!!
        assertEquals("Sausage Roll (multipack)", page.title)
        assertEquals(347, page.kcal); assertEquals(4, page.servings)
        assertTrue(page.options.isEmpty())
        assertTrue(LemyBrain.itemLine(page, null).text.startsWith("Sausage Roll (multipack): 347 kcal each, 4 in the pack (1,388 if you have the lot)"))
    }

    @Test fun sainsburysTitleIsNotTheReviewLine() {
        val texts = t("Coca-Cola Original T...", "Coca-Cola Original Taste 8x330ml", "Rated 4.7 out of 5, from 159 product reviews",
            "Add to order", "£5.75", "£2.18 / litre", "(159)", "Read reviews", "Shop Similar")
        assertEquals("Coca-Cola Original Taste 8x330ml", LemyBrain.productTitle(texts))
        assertEquals("Coca Cola Original Taste", LemyBrain.searchTerms("Coca-Cola Original Taste 8x330ml"))
    }

    @Test fun multipackSuggestsJustOne() {
        val page = LemyBrain.ItemPage("Sausage Roll (multipack)", 347, emptyList(), 4)
        val line = LemyBrain.itemLine(page, null).text
        assertTrue(line, line.contains("Just have one (347 kcal)"))
    }

    @Test fun suggestsSimilarLighterItemFromTheMenu() {
        val seen = listOf(MenuItem("Sausage Roll", 349), MenuItem("Vegan Sausage Roll", 309), MenuItem("Festive Bake", 427),
            MenuItem("Chocolate Doughnut", 252), MenuItem("Big Tasty Meal", 1150))
        val page = LemyBrain.ItemPage("Sausage Roll (multipack)", 1396, emptyList(), null)
        val line = LemyBrain.itemLine(page, null, seen).text
        assertTrue(line, line.contains("Lighter swap: Sausage Roll (349 kcal) or Vegan Sausage Roll (309 kcal)."))
        assertTrue(line, !line.contains("Doughnut"))
    }

    @Test fun burgerSwapStaysABurger() {
        val seen = listOf(MenuItem("Whopper", 660), MenuItem("Hamburger", 263), MenuItem("Chocolate Fudge Sundae", 300), MenuItem("Chicken Royale", 588))
        val swaps = LemyBrain.lighterSwaps("The Wagyu", 1139, seen).map { it.name }
        assertEquals(setOf("Whopper", "Hamburger"), swaps.toSet())
    }

    @Test fun usesHisHeadWithoutAMenu() {
        val kebab = LemyBrain.itemLine(LemyBrain.ItemPage("Large Doner Kebab", 1250, emptyList()), null).text
        assertTrue(kebab, kebab.contains("Go regular instead of large") || kebab.contains("Shish"))
        val doner = LemyBrain.itemLine(LemyBrain.ItemPage("Doner Kebab", 950, emptyList()), null).text
        assertTrue(doner, doner.contains("Shish (grilled) instead of doner"))
        val coke = LemyBrain.itemLine(LemyBrain.ItemPage("Coca-Cola (500ml)", 210, emptyList()), null).text
        assertTrue(coke, coke.contains("zero-sugar"))
        val curry = LemyBrain.itemLine(LemyBrain.ItemPage("Chicken Korma", 860, emptyList()), null, emptyList()).text
        assertTrue(curry, curry.contains("Tandoori or tikka"))
    }

    @Test fun quotesTheIdeaWhenItsOnTheMenu() {
        val seen = listOf(MenuItem("Chicken Tikka", 420), MenuItem("Plain Rice", 300))
        val line = LemyBrain.itemLine(LemyBrain.ItemPage("Chicken Tikka Masala", 980, emptyList()), null, seen).text
        assertTrue(line, line.contains("Chicken Tikka (420 kcal)") || line.contains("Chicken Tikka is 420 kcal on this menu"))
    }

    @Test fun noCaloriesStillGivesAnIdea() {
        val line = LemyBrain.itemLine(LemyBrain.ItemPage("Fried Chicken Bucket", null, emptyList()), null).text
        assertTrue(line, line.contains("Grilled beats fried"))
    }

    private val chains = LemyChains.parse(java.io.File("src/main/assets/lemy_chains.json").readText())

    @Test fun bundledChainDataLoads() {
        assertTrue(chains.size >= 5)
        assertEquals(329, chains.first { it.name == "Greggs" }.items.first { it.name == "Sausage Roll" }.kcal)
    }

    @Test fun recognisesGreggsFromTheTitleAndSuggestsASingleRoll() {
        val texts = t("Sausage Roll (multipack)", "£4.80", "0% vol • 1446 kJ/347 kcal • 4 servings", "Add", "£4.80")
        val chain = LemyChains.detect(texts, chains, "Sausage Roll (multipack)")!!
        assertEquals("Greggs", chain.name)
        val line = LemyBrain.itemLine(LemyBrain.itemPage(texts)!!, null, chain.items).text
        assertTrue(line, line.contains("Lighter swap: Sausage Roll (329 kcal) or Vegan Sausage Roll (302 kcal)."))
    }

    @Test fun recognisesChainByNameOnScreen() {
        assertEquals("McDonald's", LemyChains.detect(t("McDonald's - Aberdeen", "Big Mac®", "509 kcal"), chains)!!.name)
        assertEquals("KFC", LemyChains.detect(t("Zinger Burger"), chains)!!.name)
        assertNull(LemyChains.detect(t("Chicken Tikka Masala", "Pilau Rice"), chains))
    }

    @Test fun mcdonaldsSwapUsesOfficialFigures() {
        val mcd = chains.first { it.name == "McDonald's" }
        val swaps = LemyBrain.lighterSwaps("Big Mac", 509, mcd.items).map { it.name to it.kcal }
        assertTrue(swaps.toString(), swaps.contains("Cheeseburger" to 303))
    }

    @Test fun cokeWithNoMatchesStillGetsTheZeroSugarTip() {
        val line = LemyBrain.product("Coca-Cola Original Taste 8x330ml", null, emptyList()).text
        assertTrue(line, line.contains("zero-sugar"))
        assertTrue(LemyBrain.product("Coca-Cola Original Taste 8x330ml", null, emptyList(), offline = true).text.startsWith("Couldn't reach Open Food Facts"))
    }

    @Test fun pepsiPageReadsPepsiNotTheShopSimilarRow() {
        val texts = t("Pepsi 2L", "£5.75", "Buy any 2 for £3.50 with Nectar, £0.88 / ltr available for delivery", "Pepsi 2L", "Add", "£2.45",
            "£1.23 / litre", "Buy any 2 for £3.50 with Nectar, £0.88 / ltr", "Shop Similar", "Pepsi Max Lime No Sugar Cola Bottle 2L", "4.8/5 (34)")
        assertEquals("Pepsi 2L", LemyBrain.productTitle(texts))
        assertEquals("Pepsi", LemyBrain.searchTerms("Pepsi 2L"))
    }

    @Test fun supermarketSwapsComeFromTheSameCategory() {
        val cola = listOf("en:beverages", "en:carbonated-drinks", "en:sodas", "en:colas")
        val g = { n: String, b: String, k: Double -> LemyBrain.Grocery(n, b, k, cola, perMl = true) }
        val results = listOf(g("Pepsi Max", "Pepsi", 0.4), g("Pepsi", "Pepsi", 44.0), g("Pepsi Max Cherry", "Pepsi", 0.4))
        val ref = LemyBrain.bestMatch("Pepsi 2L", results)!!
        assertEquals("Pepsi", ref.label)
        assertEquals("en:colas", LemyBrain.category(ref))
        val sameKind = results + listOf(g("Coca-Cola Zero Sugar", "Coca-Cola", 0.2), g("Dr Pepper Zero", "Dr Pepper", 0.8), g("Coca-Cola", "Coca-Cola", 42.0))
        val alts = LemyBrain.lighterGroceries(ref, sameKind, "Pepsi 2L")
        assertEquals("Pepsi Max", alts.first().label)
        assertTrue(alts.none { it.label == "Coca-Cola" })
        val line = LemyBrain.groceryLine("Pepsi 2L", ref, alts).text
        assertTrue(line, line.startsWith("Pepsi 2L is about 44 kcal per 100 ml. Lighter of the same kind, per 100 ml: Pepsi Max (0.4)"))
    }

    @Test fun worksForNonDrinksToo() {
        val cat = listOf("en:dairies", "en:fermented-milk-products", "en:yogurts", "en:greek-style-yogurts")
        val g = { n: String, b: String, k: Double -> LemyBrain.Grocery(n, b, k, cat) }
        val ref = LemyBrain.bestMatch("Sainsbury's Greek Style Yogurt 500g", listOf(g("Greek Style Yogurt", "Sainsbury's", 133.0), g("Fat Free Greek Style Yogurt", "Sainsbury's", 57.0)))!!
        val alts = LemyBrain.lighterGroceries(ref, listOf(g("Fat Free Greek Style Yogurt", "Sainsbury's", 57.0), g("Fage Total 0%", "Fage", 54.0)), "Sainsbury's Greek Style Yogurt 500g")
        assertEquals("Fat Free Greek Style Yogurt", alts.first().name)
    }

    @Test fun alreadyLightGetsAThumbsUp() {
        val ref = LemyBrain.Grocery("Pepsi Max", "Pepsi", 0.4, emptyList(), perMl = true)
        assertEquals(Mood.PROUD, LemyBrain.groceryLine("Pepsi Max 2L", ref, emptyList()).mood)
    }

    @Test fun backArrowLabelIsNotTheProduct() {
        val texts = t("Navigate up", "Pepsi 2L", "Share", "£5.75", "Buy any 2 for £3.50 with Nectar, £0.88 / ltr", "Pepsi 2L", "Add", "£2.45", "Shop Similar")
        assertEquals("Pepsi 2L", LemyBrain.productTitle(texts))
    }

    @Test fun logChoicesForSizesAndPacks() {
        val rings = LemyBrain.ItemPage("Onion Rings", null, listOf(MenuItem("9 Onion Rings", 337), MenuItem("6 Onion Rings", 224)))
        assertEquals(listOf("6" to 224, "9" to 337), LemyBrain.logChoices(rings).map { it.label to it.kcal })
        val pack = LemyBrain.ItemPage("Sausage Roll (multipack)", 347, emptyList(), 4)
        assertEquals(listOf(347, 1388), LemyBrain.logChoices(pack).map { it.kcal })
    }
}
