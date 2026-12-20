package uk.matty77o.leanline.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanceTrackerTest {
    private fun body(dx: Float, dy: Float) = Body(Pt(100f, 100f), Pt(200f, 100f), Pt(110f, 300f), Pt(190f, 300f),
        Pt(110f + dx, 400f - dy), Pt(190f - dx, 400f + dy), Pt(110f, 500f + dy), Pt(190f, 500f - dy), Pt(60f + dx, 200f - dy * 2), Pt(240f - dx, 200f + dy * 2))

    @Test fun stillDoesNotCount() {
        val t = DanceTracker()
        for (i in 0..300) t.feed(body(0f, 0f), i * 33L)
        assertEquals(0, t.danceSeconds)
    }

    @Test fun movingCountsAndBurns() {
        val t = DanceTracker()
        for (i in 0..1800) { val s = if (i % 2 == 0) 25f else -25f; t.feed(body(s, s), i * 33L) }   // about a minute of big moves
        assertTrue(t.danceSeconds >= 55)
        assertTrue(t.kcal(80.0) > 4)
    }

    @Test fun pocketMotion() {
        val t = DanceTracker()
        for (i in 0..3000) t.feedAccel(0f, if (i % 10 < 5) 15f else 5f, 0f, i * 20L)   // shaking for 60 s
        assertTrue(t.danceSeconds >= 50)
        val still = DanceTracker()
        for (i in 0..3000) still.feedAccel(0f, 9.81f, 0f, i * 20L)
        assertEquals(0, still.danceSeconds)
    }
}
