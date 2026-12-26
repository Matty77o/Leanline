package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.engine.Rewards.Kind
import uk.matty77o.leanline.engine.Rewards.Status
import uk.matty77o.leanline.engine.Rewards.Task

class RewardsTest {
    private fun good(d: Long, steps: Int = 8000) = Rewards.Day(20000 + d, steps, 1700.0, 1800.0)
    private fun of(p: List<Rewards.Progress>, k: Kind) = p.first { it.kind == k }

    @Test fun dayOffNeeds30GoodDays() {
        assertEquals(0, of(Rewards.progress((0L until 29).map { good(it) }), Kind.DAY_OFF).earned)
        val p = of(Rewards.progress((0L until 30).map { good(it) }), Kind.DAY_OFF)
        assertEquals(1, p.earned); assertEquals(0, p.run)
    }

    @Test fun dayOffNeedsTheSteps() = assertEquals(0, of(Rewards.progress((0L until 30).map { good(it, 4000) }), Kind.DAY_OFF).earned)

    @Test fun oneBadDayResetsTheRun() {
        val days = (0L until 30).map { if (it == 20L) Rewards.Day(20020, 9000, 2400.0, 1800.0) else good(it) }
        val p = of(Rewards.progress(days), Kind.DAY_OFF)
        assertEquals(0, p.earned); assertEquals(9, p.run)
        assertEquals(1, of(Rewards.progress(days), Kind.PASS).earned)
        assertEquals(1, of(Rewards.progress(days), Kind.SHIELD).earned)   // logged every day, even the big one
    }

    @Test fun pauseDaysDontBreakARun() {
        val days = (0L until 31).map { if (it == 10L) Rewards.Day(20010, 0, 0.0, 1800.0, skip = true) else good(it) }
        assertEquals(1, of(Rewards.progress(days), Kind.DAY_OFF).earned)
    }

    @Test fun stepRewards() {
        val p = Rewards.progress((0L until 21).map { good(it, 10_500) })
        assertEquals(2, of(p, Kind.TREAT).earned); assertEquals(1, of(p, Kind.LOCK_SKIP).earned); assertEquals(3, of(p, Kind.QUIET).earned)
        assertEquals(0, of(Rewards.progress((0L until 10).map { good(it, 9_900) }), Kind.TREAT).earned)
    }

    @Test fun takeawayIsHard() {
        assertEquals(0, of(Rewards.progress((0L until 41).map { good(it) }), Kind.TAKEAWAY).earned)
        assertEquals(1, of(Rewards.progress((0L until 42).map { good(it) }), Kind.TAKEAWAY).earned)
    }

    @Test fun slips() {
        assertEquals(Rewards.SlipKind.OVER, Rewards.slip(Rewards.Day(20000, 9000, 2200.0, 1800.0))?.kind)
        assertEquals(Rewards.SlipKind.UNLOGGED, Rewards.slip(Rewards.Day(20000, 9000, 100.0, 1800.0))?.kind)
        assertEquals(Rewards.SlipKind.LOW_STEPS, Rewards.slip(Rewards.Day(20000, 1200, 1700.0, 1800.0))?.kind)
        assertNull(Rewards.slip(good(0)))
        assertNull(Rewards.slip(Rewards.Day(20000, 0, 0.0, 1800.0, skip = true)))
    }

    @Test fun pickIsStableAndLeavesTime() {
        val a = Rewards.pick(Rewards.SlipKind.OVER, 20000, 9 * 60, lockOn = false, treats = 0)
        assertNotNull(a); assertEquals(a, Rewards.pick(Rewards.SlipKind.OVER, 20000, 9 * 60, false, 0))
        assertTrue(a!!.second != Rewards.Penalty.EXTRA_LOCK && a.second != Rewards.Penalty.LOSE_TREAT)
        repeat(30) { d -> val p = Rewards.pick(Rewards.SlipKind.LOW_STEPS, 20000L + d, 10 * 60, true, 1)!!
            assertTrue(p.first.deadlineMin - 10 * 60 >= 180) }   // never "3,000 steps by midday" at 10am
        assertNull(Rewards.pick(Rewards.SlipKind.UNLOGGED, 20000, 15 * 60 + 30, false, 0))
    }

    @Test fun forfeitResolves() {
        val c = Rewards.TaskCheck(steps = 3000)
        assertEquals(Status.PENDING, Rewards.resolve(Status.PENDING, Task.WALK_5K, c, 14 * 60))
        assertEquals(Status.DONE, Rewards.resolve(Status.PENDING, Task.WALK_5K, c.copy(steps = 5000), 14 * 60))
        assertEquals(Status.APPLIED, Rewards.resolve(Status.PENDING, Task.WALK_5K, c, 18 * 60))
        assertEquals(Status.APPLIED, Rewards.resolve(Status.APPLIED, Task.WALK_5K, c.copy(steps = 9000), 20 * 60))
        assertEquals(Status.PENDING, Rewards.resolve(Status.PENDING, Task.NO_SNACKS, Rewards.TaskCheck(), 14 * 60))
        assertEquals(Status.APPLIED, Rewards.resolve(Status.PENDING, Task.NO_SNACKS, Rewards.TaskCheck(snackEntriesBeforeDeadline = 1), 14 * 60))
        assertEquals(Status.DONE, Rewards.resolve(Status.PENDING, Task.NO_SNACKS, Rewards.TaskCheck(), 18 * 60))
        assertEquals(Status.DONE, Rewards.resolve(Status.PENDING, Task.LOG_EARLY, Rewards.TaskCheck(breakfast = true, lunch = true), 11 * 60))
    }
}
