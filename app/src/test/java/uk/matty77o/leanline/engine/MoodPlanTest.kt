package uk.matty77o.leanline.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.MoodCoach.Mood
import uk.matty77o.leanline.engine.MoodCoach.Slot

class MoodPlanTest {
    @Test fun mixesTipsAndMoves() {
        Mood.entries.forEach { m ->
            val plans = (0 until 200).map { MoodCoach.plan(m, Slot.AFTERNOON, it) }
            val moves = plans.count { it.leadWithMove }
            assertTrue("$m should sometimes give a tip", moves < 150)
            assertTrue("$m should sometimes suggest moving", moves > 20)
        }
    }
    @Test fun neverExerciseTwiceInARow() {
        Mood.entries.forEach { m -> (0 until 100).forEach { assertFalse(MoodCoach.plan(m, Slot.MORNING, it, lastWasMove = true).leadWithMove) } }
    }
    @Test fun tipsHaveNoExerciseWording() {
        Mood.entries.forEach { m -> Slot.entries.forEach { s -> (0 until 10).forEach {
            val t = MoodCoach.plan(m, s, it).tipText
            assertFalse(t, t.contains("I'll count") || t.contains("GPS"))
        } } }
    }
}
