package uk.matty77o.leanline.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.lemy.LemyNameFilter

class LemyNameFilterTest {
    @Test fun friendlyNamesAreFine() {
        listOf("Lemy", "Biscuit", "Cassie", "Essex", "Peacock", "Phoebe", "Nigel", "Bob", "Scrappy", "Annalise", "Spice", "Dickens", "Bombay", "Mr Whiskers")
            .forEach { assertTrue(it, LemyNameFilter.ok(it)) }
    }
    @Test fun rudeNamesAndTheirVariantsAreRefused() {
        // Built from parts so this file isn't a list of rude words either
        val f = "fu" + "ck"; val s = "sh" + "it"
        listOf(f, f.uppercase(), "f.u.c.k", "fuuuu" + "ck", f.reversed(), "sh1t", s.replace('i', '!'), "a55", "b00bs", "c*nt", "w4nk3r", "Big D" + "ick")
            .forEach { assertFalse(it, LemyNameFilter.ok(it)) }
    }
}
