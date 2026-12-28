package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PieceMathTest {
    @Test fun countsFromLabels() {
        assertEquals(PieceMath.Count(2.0, "pigs in blankets"), PieceMath.count("2 pigs in blankets (46 g)"))
        assertEquals(PieceMath.Count(3.0, "wafers of ham"), PieceMath.count("3 wafers of ham"))
        assertEquals(PieceMath.Count(1.0, "slice"), PieceMath.count("per 1 slice"))
        assertNull(PieceMath.count("30 g")); assertNull(PieceMath.count("1 serving (30g)")); assertNull(PieceMath.count(null))
    }
    @Test fun gramsFromLabels() {
        assertEquals(46.0, PieceMath.grams("2 pigs in blankets (46 g)")!!, 0.0)
        assertEquals(250.0, PieceMath.grams("2 x 125g")!!, 0.0)
        assertEquals(1000.0, PieceMath.grams("1kg")!!, 0.0)
    }
    @Test fun maths() {
        assertEquals(23.0, PieceMath.fromServing(46.0, 2.0)!!, 1e-9)
        // 3 wafers = 33 kcal, ham 110 kcal/100 g → 30 g for 3 → 10 g each
        assertEquals(10.0, PieceMath.fromKcal(33.0, 3.0, 110.0)!!, 1e-9)
        assertEquals(25.0, PieceMath.fromPack(300.0, 12.0)!!, 1e-9)
        assertNull(PieceMath.fromKcal(33.0, 0.0, 110.0))
    }
    @Test fun singulars() {
        assertEquals("pig in blanket", PieceMath.singular("pigs in blankets"))
        assertEquals("wafer of ham", PieceMath.singular("wafers of ham"))
        assertEquals("sausage", PieceMath.singular("sausages"))
        assertEquals("slice", PieceMath.singular("slices"))
    }
}
