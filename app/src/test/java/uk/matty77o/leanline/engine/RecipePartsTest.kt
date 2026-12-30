package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipePartsTest {
    private fun n(kcal: Double, carbs: Double = 0.0, protein: Double = 0.0, fat: Double = 0.0) =
        Nutrients(kcal = kcal, protein = protein, fat = fat, carbs = carbs)

    // Example dish: 4 portions of meatballs in tomato sauce with rice (fictional values).
    private val dish = listOf(
        RecipeParts.Ingredient("Example white rice (dry)", 300.0, n(350.0, carbs = 78.0)),
        RecipeParts.Ingredient("Example beef meatballs", 480.0, n(220.0, protein = 15.0, fat = 16.0)),
        RecipeParts.Ingredient("Chopped tomatoes", 400.0, n(20.0, carbs = 3.0)),
        RecipeParts.Ingredient("Olive oil", 20.0, n(900.0, fat = 100.0)),
        RecipeParts.Ingredient("Rice vinegar", 10.0, n(20.0)),
    )

    @Test fun findsThePartsOnThePlate() {
        val s = RecipeParts.split(dish)
        assertEquals(listOf("Example white rice (dry)", "Example beef meatballs"), s.parts.map { it.name })
        assertEquals(listOf("Chopped tomatoes", "Olive oil", "Rice vinegar"), s.rest.map { it.name })
        assertTrue(RecipeParts.worthAsking(s))
        assertEquals("rice", s.parts[0].noun)
        assertEquals("meatballs", s.parts[1].noun)
    }

    @Test fun dryRiceIsCountedCooked() {
        val rice = RecipeParts.split(dish).parts[0]
        assertEquals(Cooking.Method.BOILED, rice.method)
        assertEquals(2.5, rice.yield, 1e-9)
        assertEquals(750.0, rice.servedTotalG, 1e-9)
        assertEquals(140.0, rice.servedPer100.kcal, 1e-9)
        // Already-cooked rice isn't converted, by name or by its calories.
        assertNull(RecipeParts.startingMethod("Cooked basmati rice", n(150.0)))
        assertNull(RecipeParts.startingMethod("Basmati rice pouch", n(160.0)))
        // Meatballs shrink when fried; baked they shrink about the same.
        val mb = RecipeParts.split(dish).parts[1]
        assertEquals(360.0, mb.servedTotalG, 1e-9)
        assertEquals(360.0, mb.cooked(Cooking.Method.ROASTED).servedTotalG, 1e-9)
        assertEquals(480.0 * 0.72, mb.cooked(Cooking.Method.STEWED).servedTotalG, 1e-9)
    }

    @Test fun oneOfEverythingEqualsOnePortion() {
        val s = RecipeParts.split(dish)
        val grams = s.parts.map { RecipeParts.defaultGrams(it, 4) }
        val whole = Nutrients.sum(dish.map { it.per100.scale(it.grams / 100.0) })
        assertEquals(whole.kcal / 4, RecipeParts.eaten(s, grams, 1.0, 4).kcal, 1e-6)
    }

    @Test fun moreRiceFewerMeatballs() {
        val s = RecipeParts.split(dish)
        // 250 g cooked rice (350 kcal), 60 g cooked meatballs (60 / 0.75 = 80 g raw = 176 kcal), sauce for 1 of 4
        val k = RecipeParts.eaten(s, listOf(250.0, 60.0), 1.0, 4).kcal
        assertEquals(350.0 + 176.0 + (80.0 + 180.0 + 2.0) / 4, k, 1e-6)
    }

    @Test fun aSoupIsNotSplit() {
        val s = RecipeParts.split(listOf(RecipeParts.Ingredient("Lentils", 200.0, n(300.0)), RecipeParts.Ingredient("Vegetable stock", 800.0, n(5.0))))
        assertFalse(RecipeParts.worthAsking(s))
    }
}
