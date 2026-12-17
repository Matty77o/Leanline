package uk.matty77o.leanline.health

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthSyncDedupTest {
    @Test fun sameSessionFromTwoProvidersIsMatched() {
        assertTrue(HealthSync.sameWorkoutWindow(540, 45.0, 545, 42.0))
    }

    @Test fun differentEndTimesAreNotCollapsed() {
        assertFalse(HealthSync.sameWorkoutWindow(540, 45.0, 540, 25.0))
    }

    @Test fun containedWorkoutIsNotMistakenForDuplicate() {
        assertFalse(HealthSync.sameWorkoutWindow(540, 60.0, 555, 20.0))
    }

    @Test fun zeroLengthSessionsAreNeverDuplicates() {
        assertFalse(HealthSync.sameWorkoutWindow(540, 0.0, 540, 0.0))
    }

    @Test fun sessionsAcrossMidnightCanStillMatch() {
        assertTrue(HealthSync.sameWorkoutWindow(1380, 60.0, 1385, 55.0))
    }
}
