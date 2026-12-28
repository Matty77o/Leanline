package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeguardsTest {
    @Test fun minorsGetNoDeficit() = assertEquals(0.0, Safeguards.pace(0.75, minor = true, eatingDisorder = false), 0.0)
    @Test fun edCappedAtGentle() = assertEquals(0.25, Safeguards.pace(0.75, minor = false, eatingDisorder = true), 0.0)
    @Test fun othersUnchanged() = assertEquals(0.75, Safeguards.pace(0.75, minor = false, eatingDisorder = false), 0.0)
    @Test fun age() { assertTrue(Safeguards.isMinor(2010, 2026)); assertFalse(Safeguards.isMinor(2008, 2026)); assertFalse(Safeguards.isMinor(null)) }
    @Test fun gentleMoodIsTipsWithoutSnacks() {
        MoodCoach.Mood.entries.forEach { m -> MoodCoach.Slot.entries.forEach { s -> (0 until 20).forEach {
            val p = MoodCoach.plan(m, s, it, gentle = true)
            assertFalse(p.leadWithMove); assertFalse(p.tipText, p.tipText.contains("snack", ignoreCase = true))
        } } }
    }
}
