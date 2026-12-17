package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionLabelOcrTest {
    @Test fun parsesTypicalUkPer100gRowsAndChoosesKcal() {
        val values = NutritionLabelOcr.parse("""
            Typical Values Per 100g Per 30g
            Energy 840kJ 201kcal 252kJ 60kcal
            Fat 10.5g 3.2g
            of which saturates 2.1g 0.6g
            Carbohydrate 18.0g 5.4g
            of which sugars 4.2g 1.3g
            Fibre 3.1g 0.9g
            Protein 12.4g 3.7g
            Salt 0.35g 0.11g
        """.trimIndent())
        assertEquals(201.0, values["energy"]!!, 0.001)
        assertEquals(10.5, values["fat"]!!, 0.001)
        assertEquals(2.1, values["saturates"]!!, 0.001)
        assertEquals(18.0, values["carbohydrate"]!!, 0.001)
        assertEquals(4.2, values["sugars"]!!, 0.001)
        assertEquals(3.1, values["fibre"]!!, 0.001)
        assertEquals(12.4, values["protein"]!!, 0.001)
        assertEquals(0.35, values["salt"]!!, 0.001)
    }

    @Test fun acceptsDecimalCommasAndMilligramSalt() {
        val values = NutritionLabelOcr.parse("Energy 125,5 kcal\nFat 2,5 g\nSalt 350 mg")
        assertEquals(125.5, values["energy"]!!, 0.001)
        assertEquals(2.5, values["fat"]!!, 0.001)
        assertEquals(0.35, values["salt"]!!, 0.001)
    }

    @Test fun ignoresHeadingAndUnrecognisedText() {
        assertTrue(NutritionLabelOcr.parse("Typical Values\nPer 100g\nIngredients: oats, milk").isEmpty())
    }
}
