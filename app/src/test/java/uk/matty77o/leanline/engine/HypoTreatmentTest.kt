package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.HypoTreatment.Food
import uk.matty77o.leanline.engine.HypoTreatment.Reading

class HypoTreatmentTest {
    private val m = 60_000L
    private val t0 = 1_900_000_000_000L
    private val readings = (0..300 step 5).map { min ->
        Reading(t0 + min * m, when { min < 20 -> 5.0; min < 35 -> 3.4; min < 90 -> 6.0 + (min - 35) * 0.15; min < 130 -> 7.0; min < 150 -> 3.6; else -> 6.0 })
    }
    private val foods = listOf(
        Food(1, t0 + 25 * m, "SNACK", "Example glucose tablets", 16.0),
        Food(2, t0 + 30 * m, "SNACK", "Example orange juice", 20.0),
        Food(3, t0 + 60 * m, "LUNCH", "Example sandwich", 5.0),
        Food(4, t0 + 140 * m, "SNACK", "Example jelly sweets", 15.0),
        Food(5, t0 + 200 * m, "SNACK", "Example biscuit", 12.0))

    @Test fun marksSugarySnacksDuringLows() = assertEquals(setOf(1L, 2L, 4L), HypoTreatment.ids(foods, readings))

    @Test fun groupsAndFlagsRepeatsAndRebounds() {
        val s = HypoTreatment.summarise(foods, readings, 1)
        assertEquals(2, s.count)
        assertEquals(listOf(1L, 2L), s.treatments[0].foodIds)
        assertTrue(s.treatments[0].repeated)
        assertTrue(s.treatments[0].reboundHigh)
        assertEquals(2, s.maxPerDay)
    }
}
