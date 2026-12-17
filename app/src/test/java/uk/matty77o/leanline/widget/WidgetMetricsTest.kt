package uk.matty77o.leanline.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetMetricsTest {
    @Test fun halfwayToGoalIsFiftyPercent() {
        assertEquals(50, WidgetMetrics.progress(100.0, 80.0, 90.0))
    }

    @Test fun goalReachedIsOneHundredPercent() {
        assertEquals(100, WidgetMetrics.progress(100.0, 80.0, 80.0))
    }

    @Test fun progressIsClampedBeforeStartAndBeyondGoal() {
        assertEquals(0, WidgetMetrics.progress(100.0, 80.0, 105.0))
        assertEquals(100, WidgetMetrics.progress(100.0, 80.0, 75.0))
    }

    @Test fun missingOrInvalidWeightDoesNotShowProgress() {
        assertEquals(0, WidgetMetrics.progress(null, 80.0, 90.0))
        assertEquals(0, WidgetMetrics.progress(100.0, 80.0, null))
        assertEquals(0, WidgetMetrics.progress(80.0, 80.0, 80.0))
        assertEquals(0, WidgetMetrics.progress(Double.NaN, 80.0, 90.0))
    }
}
