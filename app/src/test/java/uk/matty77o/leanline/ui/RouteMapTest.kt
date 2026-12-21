package uk.matty77o.leanline.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.ui.screens.Mercator
import uk.matty77o.leanline.ui.screens.decodeRoute

class RouteMapTest {
    @Test fun tileMathMatchesKnownTile() {
        // Greenwich (51.4779, 0.0) at zoom 10 sits in OSM tile x=512, y=340.
        assertEquals(512, (Mercator.x(0.0, 10, 256.0) / 256).toInt())
        assertEquals(340, (Mercator.y(51.4779, 10, 256.0) / 256).toInt())
    }

    @Test fun shortWalkZoomsInLongWalkZoomsOut() {
        val short = decodeRoute("51.50000,-0.10000;51.50200,-0.09800")
        val long = decodeRoute("51.50000,-0.10000;51.60000,0.05000")
        val zs = Mercator.zoom(short, 1000.0, 600.0, 256.0, 60.0); val zl = Mercator.zoom(long, 1000.0, 600.0, 256.0, 60.0)
        assertTrue("$zs > $zl", zs > zl)
        assertTrue(zs in 2..17)
    }

    @Test fun badPointsAreSkipped() = assertEquals(2, decodeRoute("1.0,2.0;oops;3.0,4.0;5.0").size)
}
