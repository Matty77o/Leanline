package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class SeizureTrendTest {
    private val z = ZoneId.of("Europe/London")
    private fun at(y: Int, m: Int, d: Int) = SeizureEvent(LocalDateTime.of(y, m, d, 12, 0).atZone(z).toInstant().toEpochMilli())

    @Test fun countsPerMonthEndingAtReportMonth() {
        val end = java.time.LocalDate.of(2030, 6, 30).toEpochDay()
        val r = SeizureTrend.monthly(listOf(at(2030, 3, 2), at(2030, 3, 20), at(2030, 6, 1)), end, z)
        assertEquals(6, r.size)                       // at least six months shown
        assertEquals(YearMonth.of(2030, 6), r.last().first)
        assertEquals(2, r.first { it.first == YearMonth.of(2030, 3) }.second)
        assertEquals(1, r.last().second)
    }

    @Test fun capsAtTwelveMonths() {
        val end = java.time.LocalDate.of(2030, 12, 31).toEpochDay()
        assertEquals(12, SeizureTrend.monthly(listOf(at(2028, 1, 1)), end, z).size)
    }
}
