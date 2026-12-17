package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantStatsTest {
    @Test fun averageUsesOnlyRecordedDays() {
        val result = AssistantStats.averageRecorded(listOf(4000.0, 8000.0, 6000.0))
        assertEquals(18000.0, result!!.total, 1e-9)
        assertEquals(6000.0, result.average, 1e-9)
        assertEquals(3, result.count)
    }

    @Test fun recordedZeroIsNotMistakenForMissingData() {
        val result = AssistantStats.averageRecorded(listOf(0.0, 5000.0))
        assertEquals(2500.0, result!!.average, 1e-9)
        assertEquals(2, result.count)
    }

    @Test fun emptyOrInvalidValuesReturnOnlyValidMeasurements() {
        assertNull(AssistantStats.averageRecorded(emptyList()))
        assertNull(AssistantStats.averageRecorded(listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0)))
        val result = AssistantStats.averageRecorded(listOf(2.0, Double.NaN, -1.0))
        assertEquals(2.0, result!!.average, 1e-9)
        assertEquals(1, result.count)
    }
}
