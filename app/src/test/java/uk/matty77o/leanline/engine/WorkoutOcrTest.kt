package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.ocr.WorkoutOcr

/** Hand-written text in the shape of fitness-app summaries (not real screenshots). */
class WorkoutOcrTest {
    @Test fun samsungStyleSummary() {
        val s = WorkoutOcr.parse("""
            Weight machine
            Workout time
            00:45:12
            Calories burned
            312 kcal
            Total calories
            401 kcal
            Avg heart rate
            118 bpm
        """.trimIndent())
        assertEquals(45.2, s.minutes!!, 0.01)
        assertEquals(312.0, s.activeKcal!!, 1e-9)
        assertEquals(401.0, s.totalKcal!!, 1e-9)
        assertEquals(118.0, s.avgHr!!, 1e-9)
    }

    @Test fun walkWithDistanceAndMinutes() {
        val s = WorkoutOcr.parse("Walking\n42 min\n3.6 km\n156 kcal")
        assertEquals(42.0, s.minutes!!, 1e-9); assertEquals(3.6, s.distanceKm!!, 1e-9); assertEquals(156.0, s.activeKcal!!, 1e-9)
        assertNull(s.totalKcal); assertNull(s.avgHr)
    }

    @Test fun hoursAndMinutes() = assertEquals(65.0, WorkoutOcr.parse("Cycling 1 h 5 min 1,050 kcal").minutes!!, 1e-9)

    @Test fun nothingFound() = assertFalse(WorkoutOcr.parse("Hello world").anything)
}
