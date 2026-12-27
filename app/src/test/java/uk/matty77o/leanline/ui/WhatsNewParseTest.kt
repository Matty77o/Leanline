package uk.matty77o.leanline.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import uk.matty77o.leanline.ui.screens.NewsItem
import uk.matty77o.leanline.ui.screens.WHATS_NEW

class WhatsNewParseTest {
    @Test fun boldLead() {
        val n = NewsItem.parse("**Fixed: button labels cut in half**, like \"Set up photo logging\".")
        assertEquals(NewsItem.Kind.FIXED, n.kind); assertEquals("Button labels cut in half", n.headline); assertEquals("Like \"Set up photo logging\".", n.body)
    }
    @Test fun colonLead() {
        val n = NewsItem.parse("Fasting timer: a live countdown on your eating window")
        assertEquals("Fasting timer", n.headline); assertEquals("A live countdown on your eating window", n.body)
    }
    @Test fun plainFixed() {
        val n = NewsItem.parse("Fixed: after a seizure the lock could flash")
        assertEquals(NewsItem.Kind.FIXED, n.kind); assertEquals("After a seizure the lock could flash", n.body)
    }
    @Test fun noStarsLeftAnywhere() {
        WHATS_NEW.flatMap { it.third }.map(NewsItem::parse).forEach { n ->
            assertFalse(n.headline.orEmpty(), NewsItem.rich(n.headline.orEmpty()).text.contains("**"))
            assertFalse(n.body, NewsItem.rich(n.body).text.contains("**"))
        }
    }
}
