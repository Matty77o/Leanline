package uk.matty77o.leanline.lock

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.matty77o.leanline.lock.DanceTracker.Level

/** Fictional movements, torso 200 px: a = arm swing, l = leg movement, h = whole-body bounce (px each way). */
class DanceTrackerTest {
    private fun body(a: Float, l: Float, h: Float) = Body(Pt(100f, 100f + h), Pt(200f, 100f + h), Pt(110f, 300f + h), Pt(190f, 300f + h),
        Pt(110f + l, 400f + h), Pt(190f - l, 400f + h), Pt(110f - l, 500f), Pt(190f + l, 500f), Pt(60f + a, 200f - a + h), Pt(240f - a, 200f + a + h))

    private fun camera(a: Float, l: Float, h: Float): Level {
        val t = DanceTracker()
        for (i in 0..1800) { val s = if ((i / 8) % 2 == 0) 1f else -1f; t.feed(body(a * s, l * s, h * s), i * 33L) }
        return Level.entries.maxBy { t.secondsAt(it) }
    }
    private fun pocket(amp: Float): Level {
        val t = DanceTracker()
        for (i in 0..3000) { val ph = (i % 25) / 25.0 * 2 * Math.PI; t.feedAccel(0f, (9.81 + amp * Math.sin(ph)).toFloat(), 0f, i * 20L) }
        return Level.entries.maxBy { t.secondsAt(it) }
    }

    @Test fun cameraLevels() {
        assertEquals(Level.STILL, camera(1f, 1f, 0.5f))
        assertEquals(Level.LIGHT, camera(120f, 0f, 0f))       // big arm waving alone isn't vigorous
        assertEquals(Level.LIGHT, camera(25f, 20f, 6f))       // swaying
        assertEquals(Level.MODERATE, camera(50f, 45f, 12f))   // stepping side to side
        assertEquals(Level.MODERATE, camera(80f, 70f, 25f))   // bouncy
        assertEquals(Level.VIGOROUS, camera(120f, 120f, 45f)) // jumping, big moves
    }

    @Test fun pocketLevels() {
        assertEquals(Level.STILL, pocket(0.05f))
        assertEquals(Level.LIGHT, pocket(1f))
        assertEquals(Level.MODERATE, pocket(3f))
        assertEquals(Level.VIGOROUS, pocket(14f))
    }
}
