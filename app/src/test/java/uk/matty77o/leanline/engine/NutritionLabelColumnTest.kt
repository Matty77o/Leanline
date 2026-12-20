package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fictional "Example Oat Flakes" label, with the per-serving column before the per 100 g one. */
class NutritionLabelColumnTest {
    private fun l(t: String, x: Int, y: Int, w: Int = 120) = OcrLine(t, x, y, x + w, y + 30)
    private val label = listOf(
        l("Typical values", 20, 0, 200), l("Per 30g serving", 300, 0, 200), l("Per 100g", 560, 0), l("%RI*", 760, 0, 60),
        l("Energy", 20, 50), l("478kJ", 300, 50), l("1593kJ", 560, 50),
        l("113kcal", 300, 85), l("379kcal", 560, 85), l("6%", 760, 85, 60),
        l("Fat", 20, 130), l("0.6g", 300, 130), l("2.0g", 560, 130), l("1%", 760, 130, 60),
        l("of which saturates", 20, 170, 220), l("0.1g", 300, 170), l("0.4g", 560, 170),
        l("Carbohydrate", 20, 210, 200), l("23g", 300, 210), l("77g", 560, 210),
        l("of which sugars", 20, 250, 200), l("4.5g", 300, 250), l("15g", 560, 250),
        l("Fibre", 20, 290), l("0.9g", 300, 290), l("3.0g", 560, 290),
        l("Protein", 20, 330), l("3.0g", 300, 330), l("10g", 560, 330),
        l("Salt", 20, 370), l("0.3g", 300, 370), l("1.0g", 560, 370)
    )

    @Test fun readsPer100ColumnNotServing() {
        val r = NutritionLabelOcr.readLabel(label, "")
        assertEquals(NutritionLabelOcr.Basis.PER_100, r.basis)
        assertTrue(r.safe)
        assertEquals(379.0, r.values["energy"]!!, 0.01)
        assertEquals(77.0, r.values["carbohydrate"]!!, 0.01)
        assertEquals(15.0, r.values["sugars"]!!, 0.01)
        assertEquals(10.0, r.values["protein"]!!, 0.01)
    }

    @Test fun scalesServingWhenNoPer100() {
        val r = NutritionLabelOcr.readLabel(label.filter { it.left < 500 }, "")
        assertEquals(NutritionLabelOcr.Basis.SCALED, r.basis)
        assertEquals(10.0, r.values["protein"]!!, 0.01)
    }

    @Test fun noHeadingsMeansNothingFilled() {
        val r = NutritionLabelOcr.readLabel(label.filter { it.top > 0 }, "")
        assertEquals(NutritionLabelOcr.Basis.UNKNOWN, r.basis)
        assertFalse(r.safe)
    }
}
