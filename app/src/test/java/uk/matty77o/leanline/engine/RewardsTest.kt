package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import uk.matty77o.leanline.engine.Rewards.Kind
import uk.matty77o.leanline.engine.Rewards.Status

class RewardsTest {
    private fun good(d: Long, steps: Int = 8000) = Rewards.Day(20000 + d, steps, 1700.0, 1800.0)
    private fun of(p: List<Rewards.Progress>, k: Kind) = p.first { it.kind == k }

    @Test fun dayOffNeeds21GoodDays() {
        assertEquals(0, of(Rewards.progress((0L until 20).map { good(it) }), Kind.DAY_OFF).earned)
        val p = of(Rewards.progress((0L until 21).map { good(it) }), Kind.DAY_OFF)
        assertEquals(1, p.earned); assertEquals(0, p.run)
    }

    @Test fun dayOffNeedsTheSteps() {
        assertEquals(0, of(Rewards.progress((0L until 21).map { good(it, 4000) }), Kind.DAY_OFF).earned)
    }

    @Test fun oneBadDayResetsTheRun() {
        val days = (0L until 21).map { if (it == 15L) Rewards.Day(20015, 9000, 2400.0, 1800.0) else good(it) }
        val p = of(Rewards.progress(days), Kind.DAY_OFF)
        assertEquals(0, p.earned); assertEquals(5, p.run)
        assertEquals(1, of(Rewards.progress(days), Kind.PASS).earned)
    }

    @Test fun pauseDaysDontBreakARun() {
        val days = (0L until 22).map { if (it == 10L) Rewards.Day(20010, 0, 0.0, 1800.0, skip = true) else good(it) }
        assertEquals(1, of(Rewards.progress(days), Kind.DAY_OFF).earned)
    }

    @Test fun treatNeedsSevenTenThousandDays() {
        assertEquals(1, of(Rewards.progress((0L until 7).map { good(it, 10_500) }), Kind.TREAT).earned)
        assertEquals(0, of(Rewards.progress((0L until 7).map { good(it, 9_900) }), Kind.TREAT).earned)
    }

    @Test fun slips() {
        assertNotNull(Rewards.slip(Rewards.Day(20000, 9000, 2200.0, 1800.0)))
        assertNotNull(Rewards.slip(Rewards.Day(20000, 9000, 100.0, 1800.0)))
        assertNotNull(Rewards.slip(Rewards.Day(20000, 1200, 1700.0, 1800.0)))
        assertNull(Rewards.slip(good(0)))
        assertNull(Rewards.slip(Rewards.Day(20000, 0, 0.0, 1800.0, skip = true)))
    }

    @Test fun forfeitResolves() {
        assertEquals(Status.PENDING, Rewards.resolve(Status.PENDING, 3000, 14 * 60))
        assertEquals(Status.DONE, Rewards.resolve(Status.PENDING, 5000, 14 * 60))
        assertEquals(Status.APPLIED, Rewards.resolve(Status.PENDING, 4999, 18 * 60))
        assertEquals(Status.APPLIED, Rewards.resolve(Status.APPLIED, 9000, 20 * 60))
    }
}
