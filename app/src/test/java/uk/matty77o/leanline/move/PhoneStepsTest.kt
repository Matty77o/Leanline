package uk.matty77o.leanline.move

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneStepsTest {
    @Test fun countsAcrossReadingsRestartsAndMidnight() {
        var s = PhoneSteps.step(null, 50_000, 10)
        assertEquals(0, s.today)
        s = PhoneSteps.step(s, 50_120, 10); assertEquals(120, s.today)   // the 100 steps (and a few)
        s = PhoneSteps.step(s, 300, 10); assertEquals(420, s.today)      // phone restarted
        s = PhoneSteps.step(s, 340, 11); assertEquals(40, s.today)       // just after midnight
        s = PhoneSteps.step(s, 500, 13); assertEquals(0, s.today)        // days missed: start again
    }
}
