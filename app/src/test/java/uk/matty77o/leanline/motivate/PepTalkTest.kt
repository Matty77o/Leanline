package uk.matty77o.leanline.motivate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PepTalkTest {
    private val line = "I am stronger than a packet of biscuits."

    @Test fun exactReadingPasses() = assertEquals(1.0, PepTalk.match(line, "I am stronger than a packet of biscuits"), 1e-9)

    @Test fun misheardWordStillPasses() =
        assertTrue(PepTalk.match(line, "I am stronger than a packet of biscuit") >= PepTalk.PASS)

    @Test fun mumblingHalfFails() = assertTrue(PepTalk.match(line, "I am stronger") < PepTalk.PASS)

    @Test fun silenceOrChatFails() {
        assertEquals(0.0, PepTalk.match(line, ""), 1e-9)
        assertTrue(PepTalk.match(line, "what's for dinner tonight") < 0.3)
    }

    @Test fun saidInTwoGoesCounts() =
        assertTrue(PepTalk.match(line, PepTalk.combine("I am stronger than", "a packet of biscuits")) >= PepTalk.PASS)

    @Test fun numbersSaidAsDigits() {
        val l = "Seventy kilos isn't a dream. It's a date in my diary, and I'm keeping it."
        assertTrue(PepTalk.match(l, "70 kilos isn't a dream it's a date in my diary and I'm keeping it") >= PepTalk.PASS)
    }

    @Test fun sameLineAllDayNoRepeatsInACycle() {
        assertEquals(PepTalk.forDay(20000), PepTalk.forDay(20000))
        val n = PepTalk.LINES.size.toLong()
        val start = (20000 / n) * n
        assertEquals(PepTalk.LINES.size, (start until start + n).map { PepTalk.forDay(it) }.toSet().size)
    }

    @Test fun timeIsBetweenTenAndEleven() = (20000L..20100L).forEach {
        val m = PepTalk.minuteForDay(it); assertTrue(m in 600..659)
    }
}
