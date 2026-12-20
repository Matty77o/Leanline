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
}
