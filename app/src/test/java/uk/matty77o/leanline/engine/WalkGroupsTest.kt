package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.engine.WalkGroups.W

class WalkGroupsTest {
    @Test fun gpsWalksFoldIntoTheLongerWalk() {
        val l = listOf(W(1, 1, 1112, 83.0, false, true), W(2, 1, 1117, 22.0, true, true), W(3, 1, 1149, 5.0, true, true),
            W(4, 1, 1173, 19.0, true, true), W(5, 1, 1260, 10.0, true, true), W(6, 1, 720, 1.0, false, false))
        assertEquals(mapOf(1L to listOf(2L, 3L, 4L)), WalkGroups.group(l))
    }

    @Test fun fitSamsungAndGpsCopiesOfOneOutingBecomeOne() {
        // Example outing: a 79 min Google Fit walk, three Samsung Health pieces and two GPS stretches, one running just past the end.
        val l = listOf(W(1, 9, 768, 11.0, false, true), W(2, 9, 768, 79.0, false, true), W(3, 9, 788, 65.0, true, true),
            W(4, 9, 788, 16.0, false, true), W(5, 9, 805, 46.0, false, true), W(6, 9, 854, 5.0, true, true),
            W(7, 9, 1000, 20.0, false, true), W(8, 10, 770, 30.0, true, true))
        val g = WalkGroups.group(l)
        assertEquals(mapOf(2L to listOf(1L, 3L, 4L, 5L, 6L)), g)
        assertEquals(setOf(1L, 3L, 4L, 5L, 6L), WalkGroups.hidden(g))
    }

    @Test fun gpsLeadsWhenNoHealthAppWalk() {
        val l = listOf(W(1, 9, 600, 30.0, true, true), W(2, 9, 620, 5.0, true, true))
        assertEquals(mapOf(1L to listOf(2L)), WalkGroups.group(l))
    }
}
