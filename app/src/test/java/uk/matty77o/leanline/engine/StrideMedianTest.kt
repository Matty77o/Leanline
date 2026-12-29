package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.track.Stride

class StrideMedianTest {
    @Test fun longWalksCountMoreAndOddOnesCantSwingIt() {
        val walks = listOf(0.74 to 6000, 0.75 to 8000, 0.76 to 5000, 1.30 to 400, 0.20 to 900)
        assertEquals(0.75, Stride.weightedMedian(walks)!!, 1e-9)
    }
    @Test fun nothingPlausibleMeansNoChange() = assertNull(Stride.weightedMedian(listOf(0.2 to 500, 2.0 to 800)))
}
