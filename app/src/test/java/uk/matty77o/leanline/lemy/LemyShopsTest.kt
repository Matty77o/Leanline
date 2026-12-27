package uk.matty77o.leanline.lemy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LemyShopsTest {
    @Test fun knownSupermarketAppsAreGroceries() {
        listOf("com.sainsburys.gol", "com.tesco.grocery.view", "com.asda.android", "com.waitrose.groceries", "com.iceland.android",
            "com.ocadoretail.mobile.android", "uk.co.coop.app").forEach { assertTrue(it, it in LemyBrain.groceries) }
        assertTrue(LemyBrain.UBER_EATS in LemyBrain.takeaways)
    }

    @Test fun otherSupermarketsAreSpottedByName() {
        assertEquals("Morrisons", LemyBrain.groceryByLabel("Morrisons Groceries"))
        assertEquals("M&S", LemyBrain.groceryByLabel("M&S Food"))
        assertEquals("Aldi", LemyBrain.groceryByLabel("Aldi UK"))
        assertEquals("Lidl", LemyBrain.groceryByLabel("Lidl Plus"))
        assertNull(LemyBrain.groceryByLabel("Calculator"))
        assertNull(LemyBrain.groceryByLabel("Maldives Guide")) // "aldi" inside another word doesn't count
    }

    @Test fun shopNamesAreLeftOutOfTheSearch() {
        assertEquals("Chicken Breast Fillets", LemyBrain.searchTerms("Tesco Finest Chicken Breast Fillets 640g"))
        assertEquals("Greek Style Yogurt", LemyBrain.searchTerms("Asda Extra Special Greek Style Yogurt 500g"))
    }
}
