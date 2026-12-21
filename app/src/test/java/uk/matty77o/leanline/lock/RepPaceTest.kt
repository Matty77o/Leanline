package uk.matty77o.leanline.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepPaceTest {
    private fun run(gapMs: Long): RepPace { val p = RepPace(Move.SQUATS); var t = 1000L; repeat(20) { p.rep(t, 80.0); t += gapMs }; return p }

    @Test fun fasterBurnsMoreSlowerBurnsLess() {
        val nominal = (Move.SQUATS.repSeconds * 1000).toLong()
        val steady = run(nominal); val fast = run((nominal * 0.7).toLong()); val slow = run((nominal * 1.6).toLong())
        assertEquals(RepPace.Level.STEADY, steady.level)
        assertEquals(RepPace.Level.FLAT_OUT, fast.level)
        assertEquals(RepPace.Level.EASY, slow.level)
        assertTrue(fast.kcal > steady.kcal && steady.kcal > slow.kcal)
        assertTrue(fast.kcal <= steady.kcal * 1.36)
    }

    @Test fun pausesDontCount() {
        val p = RepPace(Move.SQUATS); p.rep(0, 80.0); p.rep(60_000, 80.0)
        assertEquals(Move.SQUATS.repSeconds * 2, p.seconds, 0.01)
    }
}
