package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A made-up takeaway order, laid out like a delivery app's order screen. */
class TakeawayOrderTest {
    private val text = "Order details\n1 Example Street, Testville, TE1 1ST\nExample Kebab House (Testville) LTD\nOrder no. 1234567\n" +
        "1\tExample Hot Pizza, 12\"\t£11.50\n2\tYaprak Dulmasi\t£10.00\nTotal paid\t£25.66\nOpen your receipt\nSomething wrong?\nGet help"

    @Test fun readsOnlyTheItems() {
        val l = TakeawayOrder.parse(text)
        assertEquals(listOf(1 to "Example Hot Pizza, 12\"", 2 to "Yaprak Dulmasi"), l.map { it.qty to it.name })
    }

    @Test fun guessesWhatToLookUpAndATypicalPortion() {
        val p = TakeawayOrder.guess("Example Hot Pizza, 12\"", "Pepperoni, spicy beef, jalapenos, peppers and onion.")
        assertEquals("pizza meat topped", p.search); assertEquals(750.0, p.gramsEach!!, 0.1); assertTrue(p.note.contains("assumed"))
        assertEquals("pizza cheese and tomato", TakeawayOrder.guess("Margherita pizza, 10\"").search)
        assertEquals("vine leaves stuffed with rice", TakeawayOrder.guess("Yaprak Dulmasi").search)
        assertEquals(null, TakeawayOrder.guess("House special").gramsEach)   // unknown: you say how much
    }
}
