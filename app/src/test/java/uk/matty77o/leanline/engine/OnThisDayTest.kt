package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnThisDayTest {
    private val today = 20_816L

    @Test fun yearAgoWins() {
        val p = LemyStory.onThisDay(listOf(today - 366 to 96.0, today - 30 to 93.0, today - 1 to 92.4), today)!!
        assertEquals("A year ago today", p.headline)
        assertTrue(p.body.contains("3.60 kg lighter"))
    }

    @Test fun fallsBackToAMonth() {
        val p = LemyStory.onThisDay(listOf(today - 29 to 94.0, today to 93.0), today)!!
        assertEquals("A month ago today", p.headline)
    }

    @Test fun needsARecentWeighIn() = assertNull(LemyStory.onThisDay(listOf(today - 365 to 96.0, today - 20 to 93.0), today))

    @Test fun nothingOldEnough() = assertNull(LemyStory.onThisDay(listOf(today - 10 to 94.0, today to 93.0), today))
}
