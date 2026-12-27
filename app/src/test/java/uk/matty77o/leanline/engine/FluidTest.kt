package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class FluidTest {
    @Test fun exactNeverRounded() {
        assertEquals("250 ml", Fluid.label(250))
        assertEquals("500 ml", Fluid.label(500))
        assertEquals("1.25 L", Fluid.label(1250))
        assertEquals("1.5 L", Fluid.label(1500))
        assertEquals("2 L", Fluid.label(2000))
        assertEquals("0.25", Fluid.litres(250))
        assertEquals("1.33", Fluid.litres(1330))
    }
}
