package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepOverlapTest {
    private val b = Body(Sex.MALE, 36, 178.0, 92.0)

    @Test fun footballStepsAreNotCountedTwice() {
        val plain = Exercise.evaluate(b, ExerciseInput(ExerciseType.FOOTBALL, Intensity.MODERATE, 60.0))
        val withSteps = Exercise.evaluate(b, ExerciseInput(ExerciseType.FOOTBALL, Intensity.MODERATE, 60.0, sessionSteps = 6000))
        val walking = Energy.walkingNetKcal(6000, b)
        assertEquals(walking, withSteps.stepOverlapKcal, 0.01)
        assertEquals(plain.netKcal - walking, withSteps.netKcal, 0.01)
    }

    @Test fun neverGoesBelowZero() {
        val r = Exercise.evaluate(b, ExerciseInput(ExerciseType.YOGA, Intensity.LOW, 10.0, sessionSteps = 20_000))
        assertEquals(0.0, r.netKcal, 0.001)
        assertTrue(r.stepOverlapKcal >= 0)
    }

    @Test fun walksAreUntouched() {
        val r = Exercise.evaluate(b, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 30.0, sessionSteps = 3500))
        assertEquals(0.0, r.stepOverlapKcal, 0.001)
    }
}
