package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.data.GlucoseEntity
import uk.matty77o.leanline.ui.Glucose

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
    @Test fun snackGlucoseUsesEachSnacksOwnTime() {
        val start = 1_700_000_000_000L
        val readings = listOf(
            GlucoseEntity(epochMs = start - 5 * 60_000L, mmol = 3.4, direction = "Flat", externalId = "before1"),
            GlucoseEntity(epochMs = start + 15 * 60_000L, mmol = 4.1, direction = "SingleUp", externalId = "after1"),
            GlucoseEntity(epochMs = start + 60 * 60_000L, mmol = 5.2, direction = "Flat", externalId = "before2"),
            GlucoseEntity(epochMs = start + 75 * 60_000L, mmol = 5.8, direction = "Flat", externalId = "after2")
        )
        assertEquals("before1", Glucose.beforeSnack(readings, start)?.externalId)
        assertEquals("after1", Glucose.afterSnack(readings, start)?.externalId)
        val secondSnack = start + 65 * 60_000L
        assertEquals("before2", Glucose.beforeSnack(readings, secondSnack)?.externalId)
        assertEquals("after2", Glucose.afterSnack(readings, secondSnack)?.externalId)
    }

    @Test fun snackFollowUpDoesNotUsePreSnackOrTooLateReading() {
        val start = 1_700_000_000_000L
        val readings = listOf(
            GlucoseEntity(epochMs = start - 2 * 60_000L, mmol = 3.2, direction = null, externalId = "before"),
            GlucoseEntity(epochMs = start + 35 * 60_000L, mmol = 4.8, direction = null, externalId = "late")
        )
        assertEquals(null, Glucose.afterSnack(readings, start))
    }

}
