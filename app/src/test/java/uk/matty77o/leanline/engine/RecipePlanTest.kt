package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A made-up recipe-book plan ("Sam Sample", year 2030) in the same layout as real ones: overview table, day headings, Ingredients, Method, a child's note. */
class RecipePlanTest {
    private val text = """
        Example Dinner Plan 3–5 Mar
        Two adults plus Kit. Example plan for testing.
        Day
        Meal
        Approx. carbs
        Sun 3 Mar
        Example chicken rice
        ~60g
        Mon 4 Mar
        Example pies and mash
        ~90g
        Example Dinner Plan Page 1
        Sun 3 Mar: Example chicken rice and
        carrots
        English · approx. ~60g carbs per adult
        Ingredients
        • 350g chicken breast (a third of the 1kg pack)
        • Black pepper and salt
        • 1 litre water
        • 150g white rice
        • 1 tbsp oil, black pepper and salt
        • 3 carrots
        • 400g cauliflower cheese (Sam)
        • Pigs in blankets (Alex only, separate tray)
        Method
        1. Boil the chicken in the water for 20 min, then
        shred it.
        2. Cook the rice.
        Kit
        Plain chicken and soft carrots.
        Example Dinner Plan Page 2
        Mon 4 Mar: Example pies and mash
        Frozen / ready · approx. ~90g carbs per adult
        Ingredients
        • Example chicken pie 500g
        • 800g white potatoes
        • Half lamb shoulder (about 925g)
        • Example dinner pouch (Kit)
        Method
        1. Bake the pie as per the pack.
        Kit
        Pies are too salty for her: plain mash with an example pouch.
    """.trimIndent()
    private val r = RecipePlan.parse(text, LocalDate.of(2030, 2, 20))

    @Test fun oneMealPerDayOnItsDate() {
        assertTrue(RecipePlan.looksLikeRecipes(text))
        assertEquals(2, r.recipes.size)
        assertEquals("Example chicken rice and carrots", r.recipes[0].name)   // wrapped heading joined
        assertEquals(LocalDate.of(2030, 3, 3), r.recipes[0].date)
        assertEquals(60, r.recipes[0].planCarbs)
        assertEquals(8, r.recipes[0].ingredients.size)
        assertEquals(2, r.recipes[0].method.size)                            // wrapped step joined
        assertTrue(r.recipes.none { it.name.contains("Ingredients") || it.name.startsWith("1.") })
    }

    @Test fun householdAndShares() {
        assertEquals(2, r.household.adults); assertEquals(listOf("Kit"), r.household.children)
        assertEquals(1.0 / (2 + 1 / 3.0), RecipePlan.share(r.household, r.recipes[0].notes), 0.001)
        assertEquals(0.5, RecipePlan.share(r.household, r.recipes[1].notes), 0.001)   // own pouch that day
    }

    @Test fun whoEatsWhat() {
        val c = { l: String, me: String? -> RecipePlan.classify(l, me, listOf("Kit")).use }
        assertEquals(RecipePlan.Use.SKIP, c("1 litre water", "Sam"))
        assertEquals(RecipePlan.Use.SKIP, c("Black pepper and salt", "Sam"))
        assertEquals(RecipePlan.Use.SHARED, c("1 tbsp oil, black pepper and salt", "Sam"))
        assertEquals(RecipePlan.Use.MINE, c("400g cauliflower cheese (Sam)", "Sam"))
        assertEquals(RecipePlan.Use.NOT_MINE, c("400g cauliflower cheese (Sam)", "Alex"))
        assertEquals(RecipePlan.Use.MINE, c("Pigs in blankets (Alex only, separate tray)", "Alex"))
        assertEquals(RecipePlan.Use.CHILD, c("Example dinner pouch (Kit)", "Alex"))
        assertEquals(925.0, RecipePlan.classify("Half lamb shoulder (about 925g)", "Alex", listOf("Kit")).gramsOverride!!, 0.1)
    }
}
