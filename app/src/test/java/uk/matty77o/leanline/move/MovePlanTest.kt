package uk.matty77o.leanline.move

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.move.MovePlan.Action

class MovePlanTest {
    private fun m(h: Int, min: Int = 0) = h * 60 + min

    @Test fun nothingBeforeFiveAm() {
        val d = MovePlan.check(MovePlan.State(), 100, m(3), 5000)
        assertEquals(Action.NOTHING, d.action); assertEquals(120, d.nextCheckInMinutes)
    }

    @Test fun dayStartsAtFirstHundredStepsThenHourly() {
        var d = MovePlan.check(MovePlan.State(), 100, m(7), 5000)
        assertFalse(d.state.started); assertEquals(Action.NOTHING, d.action)
        d = MovePlan.check(d.state, 100, m(7, 15), 5060)
        assertFalse(d.state.started)
        d = MovePlan.check(d.state, 100, m(7, 30), 5120)
        assertTrue(d.state.started); assertEquals(Action.NOTHING, d.action); assertEquals(60, d.nextCheckInMinutes)
        // Sat still for the next hour -> alarm
        d = MovePlan.check(d.state, 100, m(8, 30), 5150)
        assertEquals(Action.ALARM, d.action)
        // Walked plenty the hour after -> quiet
        d = MovePlan.check(d.state, 100, m(9, 30), 5900)
        assertEquals(Action.NOTHING, d.action)
    }

    @Test fun tenAmAlarmEvenWithoutMorningSteps() {
        var d = MovePlan.check(MovePlan.State(), 100, m(8), 200)
        d = MovePlan.check(d.state, 100, m(9, 45), 230)
        assertEquals(Action.NOTHING, d.action)
        d = MovePlan.check(d.state, 100, m(10), 240)
        assertEquals(Action.ALARM, d.action); assertTrue(d.state.started)
    }

    @Test fun stopsAtTenPm() {
        val started = MovePlan.State(day = 100, started = true, baseline = 0, lastTotal = 1000)
        val d = MovePlan.check(started, 100, m(22), 1000)
        assertEquals(Action.NOTHING, d.action)
        assertEquals(2 * 60 + 5 * 60, d.nextCheckInMinutes)
    }

    @Test fun newDayResets() {
        val yesterday = MovePlan.State(day = 99, started = true, baseline = 0, lastTotal = 9000)
        val d = MovePlan.check(yesterday, 100, m(6), 9010)
        assertFalse(d.state.started); assertEquals(Action.NOTHING, d.action)
    }

    @Test fun phoneRestartDoesNotCountAsHugeWalk() {
        val s = MovePlan.State(day = 100, started = true, baseline = 0, lastTotal = 8000)
        val d = MovePlan.check(s, 100, m(14), 40)   // counter reset to 40 after a restart
        assertEquals(Action.ALARM, d.action)
        assertEquals(40L, d.state.lastTotal)
    }

    @Test fun unreadableStepsNeverAlarm() {
        val s = MovePlan.State(day = 100, started = true, baseline = 0, lastTotal = 8000)
        assertEquals(Action.NOTHING, MovePlan.check(s, 100, m(14), null).action)
    }
}
