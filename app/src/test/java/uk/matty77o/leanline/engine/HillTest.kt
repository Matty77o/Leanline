package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HillTest {
    private val b = Body(Sex.MALE, 36, 178.0, 92.0)

    @Test fun flatGpsWobbleIsNotAClimb() {
        val wobble = (0 until 200).map { 50.0 + listOf(0.0, 2.5, -2.0, 1.5, -3.0)[it % 5] }
        assertEquals(0.0, Gait.ascent(wobble), 0.01)
    }

    @Test fun realHillIsCounted() {
        val up = (0..60).map { 20.0 + it } + (60 downTo 0).map { 20.0 + it }
        assertEquals(60.0, Gait.ascent(up), 3.0)
    }

    @Test fun climbAddsToAWalkInSteps() {
        val flat = Exercise.evaluate(b, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 60.0))
        val hilly = Exercise.evaluate(b, ExerciseInput(ExerciseType.WALKING, Intensity.MODERATE, 60.0, ascentM = 100.0))
        assertTrue(!flat.counted)
        assertTrue(hilly.counted)
        assertEquals(1.8 * 100 * 92 / 1000.0 * 5, hilly.netKcal, 0.01)   // about 83 kcal for 100 m at 92 kg
    }
}
