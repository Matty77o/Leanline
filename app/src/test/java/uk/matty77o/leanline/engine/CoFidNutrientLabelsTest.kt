package uk.matty77o.leanline.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoFidNutrientLabelsTest {
    @Test fun macroTraceFlagsAreRecognised() {
        val flags = listOf("protein_status", "fat_status", "carbs_status")
        assertTrue(CoFidNutrientLabels.isTrace("protein", flags))
        assertTrue(CoFidNutrientLabels.isTrace("fat", flags))
        assertTrue(CoFidNutrientLabels.isTrace("carbs", flags))
        assertFalse(CoFidNutrientLabels.isTrace("sugars", flags))
    }

    @Test fun saltTraceUsesSourceSodiumFlag() {
        assertTrue(CoFidNutrientLabels.isTrace("salt", listOf("sodium")))
        assertFalse(CoFidNutrientLabels.isTrace("salt", emptyList()))
    }

    @Test fun missingTraceFlagDoesNotMarkMeasuredZeroAsTrace() {
        assertFalse(CoFidNutrientLabels.isTrace("fibre", listOf("fibre not reported in CoFID for this food")))
        assertFalse(CoFidNutrientLabels.isTrace("protein", emptyList()))
    }
}
