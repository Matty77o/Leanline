package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelCauseTest {
    private fun n(kcal: Double, p: Double, f: Double, c: Double, fibre: Double = 0.0) =
        Nutrients(kcal, p, f, 0.0, c, 0.0, fibre, 0.0, 0.0)

    @Test fun matchingLabelHasNoCause() {
        val r = Nutrition.check(n(4 * 10 + 9 * 5 + 4 * 50 + 2 * 3.0, 10.0, 5.0, 50.0, 3.0))
        assertTrue(r.ok); assertNull(r.likelyCause)
    }

    @Test fun spotsKilojoules() {
        val kcal = 4 * 10 + 9 * 5 + 4 * 50.0
        val r = Nutrition.check(n(kcal * 4.184, 10.0, 5.0, 50.0))
        assertTrue(!r.ok); assertTrue(r.likelyCause!!.contains("kJ"))
    }

    @Test fun spotsUsStyleCarbs() {
        // US label: 60 g carbs including 10 g fibre → real energy uses 50 g available carbs + fibre.
        val real = 4 * 10 + 9 * 5 + 4 * 50 + 2 * 10.0
        val r = Nutrition.check(n(real, 10.0, 5.0, 60.0, 10.0))
        assertTrue(!r.ok); assertEquals(true, r.likelyCause?.contains("US-style"))
    }
}
