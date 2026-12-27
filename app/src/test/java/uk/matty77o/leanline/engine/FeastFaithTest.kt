package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Feast days set by religion, and the Hebrew-calendar dates (needs Android's calendar, so Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FeastFaithTest {
    private fun dates(id: String, y: Int) = FeastDays.CATALOGUE.first { it.id == id }.dates(y)

    @Test fun hebrewDatesMatchPublishedCalendars() {
        assertEquals(listOf(LocalDate.of(2026, 9, 12), LocalDate.of(2026, 9, 13)), dates("rosh_hashanah", 2026))
        assertEquals(LocalDate.of(2027, 10, 2), dates("rosh_hashanah", 2027).first())
        assertEquals(LocalDate.of(2026, 4, 2), dates("passover", 2026).first())
        assertEquals(LocalDate.of(2027, 4, 22), dates("passover", 2027).first())
        assertEquals(listOf(LocalDate.of(2026, 12, 5)), dates("hanukkah", 2026))
    }

    @Test fun listedDatesOnlyNoGuesses() {
        assertEquals(listOf(LocalDate.of(2027, 10, 29)), dates("diwali", 2027))
        assertEquals(listOf(LocalDate.of(2028, 4, 13)), dates("vaisakhi", 2028))
        assertTrue(dates("diwali", 2040).isEmpty())
    }

    @Test fun presetsFollowReligion() {
        val F = FeastDays.Faith.entries
        fun p(f: FeastDays.Faith) = FeastDays.preset("GB", f)
        assertEquals(FeastDays.defaultsFor("GB"), p(FeastDays.Faith.NOT_SAID))
        assertTrue(p(FeastDays.Faith.MUSLIM).containsAll(setOf("eid_fitr", "eid_adha")))
        assertFalse(p(FeastDays.Faith.MUSLIM).contains("christmas"))
        assertTrue(p(FeastDays.Faith.CHRISTIAN).containsAll(setOf("christmas", "easter")))
        assertFalse(p(FeastDays.Faith.CHRISTIAN).contains("eid_fitr"))
        assertTrue(p(FeastDays.Faith.JEWISH).containsAll(setOf("passover", "rosh_hashanah", "hanukkah")))
        assertTrue(p(FeastDays.Faith.SIKH).containsAll(setOf("vaisakhi", "diwali")))
        assertTrue(p(FeastDays.Faith.HINDU).contains("diwali"))
        // Everyone in the UK keeps the national ones
        F.forEach { f -> assertTrue(f.name, p(f).containsAll(setOf("boxing", "hogmanay", "burns", "new_year"))) }
        // Christmas as local culture for no religion
        assertTrue(p(FeastDays.Faith.NONE).contains("christmas"))
    }
}
