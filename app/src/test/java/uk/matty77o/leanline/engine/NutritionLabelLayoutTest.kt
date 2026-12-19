package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NutritionLabelLayoutTest {
    // A typical UK table photographed straight on: labels in one column, per 100g, per portion and %RI to the right.
    private fun row(label: String, y: Int, vararg cells: Pair<Int, String>) =
        listOf(OcrLine(label, 40, y, 300, y + 40)) + cells.map { (x, t) -> OcrLine(t, x, y, x + 140, y + 40) }

    private val table = listOf(
        OcrLine("Typical values", 40, 0, 300, 40), OcrLine("Per 100g", 420, 0, 560, 40), OcrLine("Per portion (30g)", 620, 0, 860, 40)
    ) + row("Energy", 60, 420 to "1046kJ", 640 to "314kJ", 880 to "4%") +
        listOf(OcrLine("250kcal", 420, 105, 560, 145), OcrLine("75kcal", 640, 105, 780, 145)) +
        row("Fat", 160, 420 to "10g", 640 to "3.0g", 880 to "4%") +
        row("of which saturates", 210, 420 to "3.1g", 640 to "0.9g", 880 to "5%") +
        row("Carbohydrate", 260, 420 to "30g", 640 to "9.0g") +
        row("of which sugars", 310, 420 to "12g", 640 to "3.6g", 880 to "4%") +
        row("Fibre", 360, 420 to "3.0g", 640 to "0.9g") +
        row("Protein", 410, 420 to "8.5g", 640 to "2.6g") +
        row("Salt", 460, 420 to "0.75g", 640 to "0.23g", 880 to "4%")

    @Test fun readsTheTableEvenWhenTextComesColumnByColumn() {
        // Column-by-column plain text, which the old line-by-line reader couldn't match up.
        val text = "Typical values\nEnergy\nFat\nof which saturates\nCarbohydrate\nof which sugars\nFibre\nProtein\nSalt\n" +
            "Per 100g\n1046kJ\n250kcal\n10g\n3.1g\n30g\n12g\n3.0g\n8.5g\n0.75g"
        val v = NutritionLabelOcr.read(table, text)
        assertEquals(250.0, v["energy"]!!, 0.01)
        assertEquals(10.0, v["fat"]!!, 0.01)
        assertEquals(3.1, v["saturates"]!!, 0.01)
        assertEquals(30.0, v["carbohydrate"]!!, 0.01)
        assertEquals(12.0, v["sugars"]!!, 0.01)
        assertEquals(3.0, v["fibre"]!!, 0.01)
        assertEquals(8.5, v["protein"]!!, 0.01)
        assertEquals(0.75, v["salt"]!!, 0.01)
        assertNull(NutritionLabelOcr.check(v))
        assertNull(NutritionLabelOcr.impossible(v))
    }

    @Test fun kilojoulesOnlyIsConverted() {
        val v = NutritionLabelOcr.read(emptyList(), "Energy 1046kJ\nFat 10g")
        assertEquals(250.0, v["energy"]!!, 0.5)
    }

    @Test fun flagsAMisreadG() {
        // "10g" of fat misread as "109"
        val v = mapOf("energy" to 250.0, "fat" to 109.0, "carbohydrate" to 30.0, "protein" to 8.5, "saturates" to 3.1)
        assertNotNull(NutritionLabelOcr.impossible(v))
        assertNotNull(NutritionLabelOcr.check(mapOf("energy" to 250.0, "fat" to 19.0, "carbohydrate" to 30.0, "protein" to 8.5)))
    }
}
