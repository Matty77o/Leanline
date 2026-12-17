package uk.matty77o.leanline.companion

import org.junit.Assert.*
import org.junit.Test

class TakeawayNutritionTest {
    @Test fun scalesPerHundredValuesToEnteredServing() {
        val result = TakeawayNutrition.portion(350.0, 200.0, 25.0, 10.0, 8.0, 3.0)!!
        assertEquals(700.0, result.kcal, 0.001)
        assertEquals(87.5, result.carbs, 0.001)
        assertEquals(35.0, result.protein, 0.001)
        assertEquals(28.0, result.fat, 0.001)
        assertEquals(10.5, result.fibre!!, 0.001)
    }

    @Test fun rejectsMissingOrImplausiblePortionWeights() {
        assertNull(TakeawayNutrition.portion(0.0, 200.0, 20.0, 10.0, 5.0, null))
        assertNull(TakeawayNutrition.portion(3001.0, 200.0, 20.0, 10.0, 5.0, null))
        assertNull(TakeawayNutrition.portion(Double.NaN, 200.0, 20.0, 10.0, 5.0, null))
    }

    @Test fun missingFibreStaysMissing() {
        val result = TakeawayNutrition.portion(150.0, 180.0, 30.0, 8.0, 6.0, null)!!
        assertNull(result.fibre)
    }
}
