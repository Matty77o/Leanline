package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.engine.GlucoseGate.Gate

class GlucoseGateTest {
    @Test fun gates() {
        assertEquals(Gate.BLOCK, GlucoseGate.decide(3.8, "Flat", 5))
        assertEquals(Gate.BLOCK, GlucoseGate.decide(4.6, "SingleDown", 5))
        assertEquals(Gate.NORMAL, GlucoseGate.decide(4.6, "Flat", 5))
        assertEquals(Gate.NORMAL, GlucoseGate.decide(10.1, "Flat", 5))
        assertEquals(Gate.BOOST, GlucoseGate.decide(10.2, "SingleUp", 5))
        assertEquals(Gate.NORMAL, GlucoseGate.decide(3.2, "Flat", 45))   // too old to trust
        assertEquals(Gate.NORMAL, GlucoseGate.decide(null, null, null))
    }
}
