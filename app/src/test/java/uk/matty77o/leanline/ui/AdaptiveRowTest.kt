package uk.matty77o.leanline.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveRowTest {
    @Test fun fitsOnOneLine() = assertEquals(listOf(listOf(0, 1, 2)), adaptiveRows(listOf(100, 100, 100), 320, 8))
    @Test fun mainButtonAloneOnTopWhenThreeDontFit() = assertEquals(listOf(listOf(0), listOf(1, 2)), adaptiveRows(listOf(150, 140, 130), 300, 8))
    @Test fun stacksWhenEvenTwoDontFit() = assertEquals(listOf(listOf(0), listOf(1), listOf(2)), adaptiveRows(listOf(250, 250, 250), 300, 8))
    @Test fun twoButtonsWrap() = assertEquals(listOf(listOf(0), listOf(1)), adaptiveRows(listOf(200, 200), 300, 8))
    @Test fun empty() = assertEquals(emptyList<List<Int>>(), adaptiveRows(emptyList(), 300, 8))
}
