package uk.matty77o.leanline.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.lemy.Mood

class WidgetLineTest {
    private fun s(eaten: Double, minute: Int) = WidgetMetrics.State(eaten, 1800.0, 60.0, 120.0, 1200, 2000, 5000, minute)
    @Test fun moods() {
        assertEquals(Mood.WORRIED, WidgetMetrics.mood(s(2100.0, 14 * 60)))
        assertEquals(Mood.SLEEPY, WidgetMetrics.mood(s(1500.0, 23 * 60)))
        assertEquals(Mood.PROUD, WidgetMetrics.mood(s(1500.0, 19 * 60)))
        assertEquals(Mood.HAPPY, WidgetMetrics.mood(s(500.0, 12 * 60)))
    }
    @Test fun statsAndLines() {
        assertTrue(WidgetMetrics.stats(s(500.0, 12 * 60)).contains("5,000 steps"))
        assertTrue(WidgetMetrics.line(s(2100.0, 14 * 60)).contains("over"))
        assertEquals(1f, WidgetMetrics.fraction(s(2500.0, 12 * 60)))
    }
}
