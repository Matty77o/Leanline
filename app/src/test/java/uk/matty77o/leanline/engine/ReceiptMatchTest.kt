package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptMatchTest {
    @Test fun dropsBagsAndDiscounts() {
        assertFalse(ReceiptMatch.isFood("Carrier bag"))
        assertFalse(ReceiptMatch.isFood("Nectar price saving"))
        assertTrue(ReceiptMatch.isFood("Bananas"))
    }
    @Test fun cleansSizesAndShopNames() = assertEquals("semi skimmed milk", ReceiptMatch.clean("Sainsbury's Semi Skimmed Milk 2 Pints 1.13L"))
    @Test fun queriesGoFromSpecificToGeneral() =
        assertEquals(listOf("hovis wholemeal medium bread", "medium bread", "bread"), ReceiptMatch.queries("Hovis Wholemeal Medium Bread 800g"))
    @Test fun guessesWhereItGoes() {
        assertEquals("FREEZER", ReceiptMatch.place("Frozen garden peas"))
        assertEquals("FRIDGE", ReceiptMatch.place("Mature cheddar"))
        assertEquals("CUPBOARD", ReceiptMatch.place("Baked beans"))
    }
    @Test fun ticksShoppingItems() {
        assertTrue(ReceiptMatch.matchesShopping("Semi skimmed milk 2 pints", "milk"))
        assertTrue(ReceiptMatch.matchesShopping("Bananas loose", "banana"))
        assertFalse(ReceiptMatch.matchesShopping("Oat milk", "cheese"))
    }
}
