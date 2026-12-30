package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidsTest {
    @Test fun obviousDrinks() {
        listOf("Coffee and Milk", "Irn Bru Extra", "Semi-skimmed milk", "Coca-Cola Zero", "Tropicana orange juice", "Carling lager",
            "Tea with milk", "Innocent smoothie", "Heinz cream of tomato soup", "Red Bull").forEach { assertTrue(it, Liquids.looksLiquid(it)) }
    }
    @Test fun notDrinks() {
        listOf("Cadbury Dairy Milk chocolate bar", "Homemade M&S cookies", "Hovis wholemeal bread", "Mature cheddar", "Instant coffee granules",
            "PG Tips tea bags", "Bananas", "Ice cream").forEach { assertFalse(it, Liquids.looksLiquid(it)) }
    }
    @Test fun milkIsHeavierThanWater() = assertEquals(257.5, Liquids.gramsFor(250.0, "Semi-skimmed milk", per100ml = false), 0.01)
    @Test fun labelsPer100mlNeedNoConversion() = assertEquals(330.0, Liquids.gramsFor(330.0, "Irn Bru", per100ml = true), 0.0)
}
