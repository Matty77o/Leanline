package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Lemy Wrapped on a fictional year ("Sam Sample", 2030). */
class LemyYearTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2030, m, day).toEpochDay()
    private fun input(glucose: Boolean = false, lost: Boolean = true) = LemyYear.Input(
        2030, "Sam Sample", d(11, 1), d(12, 20), 40, 310, 72_000.0, listOf("Example porridge" to 30, "Example chicken salad" to 18),
        "Breakfast", 1800.0, 28, 110.0, 120.0, 22.0, 0.1, 400_000L, 50, d(11, 14) to 15_200, 290.0, 20, 600.0, "Walking", 40,
        d(11, 1) to 80.0, d(12, 20) to if (lost) 76.5 else 80.4, 7.1, d(11, 9) to 8.6, 90, "🙂" to "Good", 18, 85.0, glucose, if (glucose) 72.0 else null, null, "Have an egg at breakfast.")

    @Test fun wrappedHasFestivePagesAndRealNumbers() {
        val s = LemyYear.story(input())
        assertEquals(LemyStory.Tone.CHRISTMAS, s.pages.first().tone)
        assertTrue(s.pages.any { it.tone == LemyStory.Tone.NEW_YEAR && it.effect == LemyStory.Effect.FIREWORKS && it.sound == LemyStory.Sound.FIREWORKS })
        assertTrue(s.pages.any { it.headline.contains("Merry Christmas") && it.sound == LemyStory.Sound.JINGLE })
        assertTrue(s.pages.any { it.headline == "Your number one: Example porridge" })
        assertTrue(s.pages.any { it.headline == "3.5 kg lighter" && it.effect == LemyStory.Effect.CONFETTI })
        assertTrue(s.pages.any { it.body.contains("marathons") })
        assertTrue(s.subtitle.contains("November"))
        assertFalse(s.pages.any { it.tone == LemyStory.Tone.GLUCOSE })
        assertTrue(LemyYear.story(input(glucose = true)).pages.any { it.tone == LemyStory.Tone.GLUCOSE && it.body.contains("diabetes team") })
    }

    @Test fun kindWhenWeightWentUp() {
        val w = LemyYear.story(input(lost = false)).pages.first { it.tone == LemyStory.Tone.WEIGHT }
        assertEquals(LemyStory.Effect.NONE, w.effect); assertTrue(w.body.contains("only one part"))
    }

    @Test fun persona() = assertEquals("The Steady Logger", LemyYear.persona(input()).title)

    @Test fun shownDecemberToMidJanuary() {
        assertEquals(2030, LemyYear.yearFor(LocalDate.of(2030, 12, 1)))
        assertEquals(2030, LemyYear.yearFor(LocalDate.of(2031, 1, 10)))
        assertNull(LemyYear.yearFor(LocalDate.of(2031, 1, 20)))
        assertNull(LemyYear.yearFor(LocalDate.of(2030, 7, 1)))
    }
}
