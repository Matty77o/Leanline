package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.net.Nightscout

class NightscoutParseTest {
    @Test fun convertsMgdlToMmolAndSkipsBadValues() {
        val json = """[{"_id":"a1","sgv":180,"date":1700000000000,"direction":"Flat"},
                       {"_id":"a2","sgv":5,"date":1700000300000},
                       {"_id":"a3","date":1700000600000}]"""
        val l = Nightscout.parse(json)
        assertEquals(1, l.size)
        assertEquals(180 / 18.0182, l[0].mmol, 1e-9)
        assertEquals("ns:a1", l[0].externalId)
        assertEquals("Flat", l[0].direction)
    }
}
