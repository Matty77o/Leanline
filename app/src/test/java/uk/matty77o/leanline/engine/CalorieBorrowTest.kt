package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class CalorieBorrowTest {
    @Test fun todayUpTomorrowDownSameAmount() {
        val b = listOf(CalorieBorrow.Borrow(100, 300.0))
        assertEquals(300.0, CalorieBorrow.adjustment(100, b), 1e-9)
        assertEquals(-300.0, CalorieBorrow.adjustment(101, b), 1e-9)
        assertEquals(0.0, CalorieBorrow.adjustment(102, b), 1e-9)
    }

    @Test fun cappedAt500ADay() {
        assertEquals(500.0, CalorieBorrow.maxToday(100, emptyList(), 2200.0, 1500.0), 1e-9)
        assertEquals(200.0, CalorieBorrow.maxToday(100, listOf(CalorieBorrow.Borrow(100, 300.0)), 2200.0, 1500.0), 1e-9)
    }

    @Test fun tomorrowNeverBelowSafeMinimum() {
        assertEquals(150.0, CalorieBorrow.maxToday(100, emptyList(), 1650.0, 1500.0), 1e-9)
        assertEquals(0.0, CalorieBorrow.maxToday(100, emptyList(), 1400.0, 1500.0), 1e-9)
    }
}
