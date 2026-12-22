package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreatSchedulerTest {
    private val likes = listOf(ExerciseType.WALKING, ExerciseType.CYCLING)

    @Test fun treatsFitWithExerciseFirstThenBorrowing() {
        val w = listOf(TreatScheduler.Want("Example pizza", 2200.0, 5), TreatScheduler.Want("Example takeaway", 2000.0, 6), TreatScheduler.Want("Example cake", 500.0, null, 4))
        val p = TreatScheduler.plan(w, 2000.0, 2600.0, 100.0, likes)
        assertTrue(p.fits)
        assertTrue(p.days[5].exercise != null && p.days[6].exercise != null)
        // Proper meals are always kept.
        p.days.forEach { assertTrue(it.mealsKcal >= TreatScheduler.mealFloor(2000.0) - 0.01) }
        // The cake is spread over four different days.
        assertEquals(4, p.days.count { d -> d.treats.any { it.name == "Example cake" } })
        assertTrue(p.kgThisWeek > 0)
    }

    @Test fun safeLimitsAreNeverPassed() {
        val p = TreatScheduler.plan(List(7) { TreatScheduler.Want("Example feast", 3000.0, it) }, 2000.0, 2600.0, 100.0, likes)
        assertTrue(!p.fits)
        assertTrue(p.exerciseMinutes <= TreatScheduler.MAX_MIN_WEEK)
        p.days.forEach { assertTrue((it.exercise?.minutes ?: 0) <= TreatScheduler.MAX_MIN_DAY) }
        assertTrue(TreatScheduler.suggestions(p).isNotEmpty())
    }

    @Test fun noExerciseWhenPaused() {
        val p = TreatScheduler.plan(listOf(TreatScheduler.Want("Example pizza", 2200.0, 0)), 2000.0, 2600.0, 100.0, likes, exerciseAllowed = false)
        assertTrue(p.days.all { it.exercise == null })
    }
}
