package uk.matty77o.leanline.engine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.net.OpenFoodFacts

/** Parser tests use a hand-written sample in Open Food Facts' JSON shape (not real product data). */
class OffParseTest {
    private val sample = """
    {"code":"5000000000001","product_name":"Test Oat Bar","brands":"ExampleBrand, Other",
     "quantity":"4 x 35 g","serving_size":"35 g","serving_quantity":35,
     "countries_tags":["en:united-kingdom"],"data_sources_tags":["producers","app-xyz"],
     "nutriments":{"energy-kj_100g":1800,"proteins_100g":8,"fat_100g":15,"saturated-fat_100g":3,
       "carbohydrates_100g":60,"sugars_100g":20,"fiber_100g":6,"sodium_100g":0.2},
     "last_modified_t":1700000000}
    """.trimIndent()

    @Test fun parsesUkProduct() {
        val p = OpenFoodFacts.parse(JSONObject(sample))!!
        assertEquals("Test Oat Bar", p.name); assertEquals("ExampleBrand", p.brand)
        assertEquals(1800 / 4.184, p.kcal!!, 1e-9)
        assertEquals(0.5, p.salt!!, 1e-9)
        assertTrue(p.ukConfirmed); assertTrue(p.manufacturerData); assertFalse(p.isLiquid); assertFalse(p.nutritionPer100ml)
        assertEquals(35.0, p.servingG!!, 1e-9)
        assertTrue(p.missing.isEmpty())
    }

    @Test fun missingNutrientsStayMissing() {
        val p = OpenFoodFacts.parse(JSONObject("""{"product_name":"Mystery","nutriments":{"energy-kcal_100g":100},"quantity":"500 ml"}"""))!!
        assertNull(p.protein); assertFalse(p.usable); assertTrue(p.isLiquid); assertFalse(p.ukConfirmed)
        assertTrue(p.missing.contains("protein"))
        assertTrue(p.reliability.startsWith("Community"))
    }

    @Test fun liquidUsesOnlyItsPer100MlNutrientsWhenAvailable() {
        val p = OpenFoodFacts.parse(JSONObject("""{
          "product_name":"Milk drink","quantity":"500 ml","serving_size":"250 ml","serving_quantity":250,
          "nutriments":{"energy-kcal_100ml":42,"energy-kcal_100g":60,"proteins_100ml":1.2,"proteins_100g":2.0,
            "fat_100ml":1.5,"fat_100g":2.5,"carbohydrates_100ml":4.8,"carbohydrates_100g":8.0}
        }"""))!!
        assertTrue(p.isLiquid)
        assertTrue(p.nutritionPer100ml)
        assertEquals(42.0, p.kcal!!, 1e-9)
        assertEquals(1.2, p.protein!!, 1e-9)
        assertEquals(250.0, p.servingG!!, 1e-9)
        assertTrue(p.toFood().isLiquid)
    }

    @Test fun liquidWithoutPer100MlDataRetainsGramBasis() {
        val p = OpenFoodFacts.parse(JSONObject("""{
          "product_name":"Liquid sample","quantity":"500 ml","serving_size":"250 ml","serving_quantity":250,
          "nutriments":{"energy-kcal_100g":60,"proteins_100g":2.0,"fat_100g":2.5,"carbohydrates_100g":8.0}
        }"""))!!
        assertTrue(p.isLiquid)
        assertFalse(p.nutritionPer100ml)
        assertEquals(60.0, p.kcal!!, 1e-9)
        assertNull(p.servingG)
        assertFalse(p.toFood().isLiquid)
        assertTrue(p.toFood().reliability.contains("per 100 g"))
    }

    @Test fun namelessProductRejected() = assertNull(OpenFoodFacts.parse(JSONObject("""{"code":"1"}""")))
}
