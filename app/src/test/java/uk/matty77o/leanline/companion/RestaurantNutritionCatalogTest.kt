package uk.matty77o.leanline.companion

import org.junit.Assert.*
import org.junit.Test

class RestaurantNutritionCatalogTest {
    @Test fun kfcItemMatchesOnlyWhenRestaurantAndExactItemAreVisible() {
        val matches = RestaurantNutritionCatalog.match(listOf("KFC", "Zinger Burger", "£6.49"))
        assertEquals(1, matches.size)
        assertEquals("Zinger Burger", matches.single().item)
        assertEquals(468.0, matches.single().kcal, 0.001)
        assertEquals(43.0, matches.single().carbs, 0.001)
    }

    @Test fun kidsMiniFilletUsesItsOwnServingValues() {
        val match = RestaurantNutritionCatalog.match(listOf("KFC", "Kids Mini Fillet Burger")).single()
        assertEquals(258.0, match.kcal, 0.001)
        assertEquals(28.0, match.carbs, 0.001)
    }

    @Test fun genericBurgerDoesNotGetMislabelledAsKfc() {
        assertTrue(RestaurantNutritionCatalog.match(listOf("Burger", "Chicken Burger", "£5.99")).isEmpty())
    }

    @Test fun dominosPepperoniPassionReturnsPublishedSizeVariantsAndSliceValues() {
        val matches = RestaurantNutritionCatalog.match(listOf("Domino's", "Pepperoni Passion"))
        assertEquals(4, matches.size)
        val large = matches.first { it.variant.startsWith("Large") }
        assertEquals(2642.0, large.kcal, 0.001)
        assertEquals(264.2, large.carbs, 0.001)
        assertEquals(264.0, large.perSlice!!.kcal, 0.001)
        assertEquals(26.4, large.perSlice!!.carbs, 0.001)
    }

    @Test fun pizzaDoesNotMatchWithoutRestaurantBrand() {
        assertTrue(RestaurantNutritionCatalog.match(listOf("Pepperoni Passion", "Large Classic Crust")).isEmpty())
    }

    @Test fun unknownMenuItemsNeverFallBackToAnExactRestaurantMatch() {
        assertTrue(RestaurantNutritionCatalog.match(listOf("KFC", "Mega Chicken Feast XL")).isEmpty())
    }
}
