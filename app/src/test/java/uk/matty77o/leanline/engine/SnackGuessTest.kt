package uk.matty77o.leanline.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnackGuessTest {
    @Test fun ingredientsAreNotSnacks() {
        listOf("Example Lemon Juice", "Example Grated Cheddar Cheese", "Example wafer thin ham", "Example Greek style natural yogurt",
            "Example chicken seasoning", "Example sunflower oil").forEach { assertFalse(it, SnackAdvisor.looksLikeSnack(it)) }
    }
    @Test fun clearSnacksAre() {
        listOf("Example milk chocolate bar", "Example salted crisps", "Example digestive biscuits", "Example chocolate brownie", "Example plain chocolate")
            .forEach { assertTrue(it, SnackAdvisor.looksLikeSnack(it)) }
    }
}
