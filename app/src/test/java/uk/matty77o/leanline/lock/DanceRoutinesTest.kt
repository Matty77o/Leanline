package uk.matty77o.leanline.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanceRoutinesTest {
    @Test fun everyStepHasFrames() = DanceRoutines.Step.entries.forEach { s ->
        val f = s.frames(); assertTrue(s.name, f.size >= 2); f.forEach { assertEquals(s.name, 11, it.p.size) } }

    @Test fun gentleHasNoJumps() = assertTrue(DanceRoutines.ALL.first { it.gentle }.parts.all { it.step.noJump })

    @Test fun partialCalories() {
        val r = DanceRoutines.ALL.first { it.id == "cardio" }
        assertEquals(r.kcal(80.0), r.kcalUpTo(80.0, r.seconds), 0.001)
        assertTrue(r.kcalUpTo(80.0, 60) < r.kcal(80.0))
        assertEquals(DanceTracker.Level.LIGHT, r.levelUpTo(60))   // starts with marching
    }
}
