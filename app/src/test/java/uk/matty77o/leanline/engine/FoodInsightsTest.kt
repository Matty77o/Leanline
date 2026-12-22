package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.FoodInsights.Entry

class FoodInsightsTest {
    @Test fun topSourcesMergeByName() {
        val s = FoodInsights.topSources(listOf(Entry(1, 0, "Example cola", 35.0), Entry(2, 0, "example cola ", 35.0), Entry(1, 0, "Example biscuit", 10.0)))
        assertEquals("Example cola", s.first().name); assertEquals(0.875, s.first().share, 0.001); assertEquals(2, s.first().times)
    }

    @Test fun timingFindsLateEating() {
        val e = (0L until 10L).flatMap { d -> listOf(Entry(20000 + d, 8 * 60, "Example", 900.0), Entry(20000 + d, if (d % 2 == 0L) 21 * 60 + 30 else 19 * 60, "Example", 900.0)) }
        val t = FoodInsights.timing(e, (0L..11L).associate { 20000 + it to 90.0 - it * 0.1 })
        assertEquals(5, t.lateDays); assertEquals(5, t.otherDays)
        assertEquals(25.0, t.lateSharePct!!, 0.01)
    }

    @Test fun fastingWindow() {
        val z = java.time.ZoneId.of("Europe/London")
        val now = java.time.LocalDateTime.of(2030, 1, 10, 7, 0).atZone(z).toInstant().toEpochMilli()
        val last = java.time.LocalDateTime.of(2030, 1, 9, 19, 30).atZone(z).toInstant().toEpochMilli()
        val s = FastingTimer.state(now, last, 12 * 60, 8, z)   // 16:8, eating 12:00–20:00
        assertFalse(s.eatingNow); assertEquals(11 * 60 + 30L, s.fastedMin); assertEquals(5 * 60L, s.nextChangeMin)
        val s2 = FastingTimer.state(now + 6 * 3_600_000L, last, 12 * 60, 8, z)
        assertTrue(s2.eatingNow); assertEquals(7 * 60L, s2.nextChangeMin)
    }
}
