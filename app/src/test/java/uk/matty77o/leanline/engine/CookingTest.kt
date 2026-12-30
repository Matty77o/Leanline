package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CookingTest {
    @Test fun recognisesFoods() {
        assertEquals(Cooking.Kind.POULTRY, Cooking.kind("Chicken breast fillets"))
        assertEquals(Cooking.Kind.MINCE, Cooking.kind("Beef meatballs"))
        assertEquals(Cooking.Kind.MINCE, Cooking.kind("Chicken sausages"))
        assertEquals(Cooking.Kind.RICE, Cooking.kind("Basmati rice"))
        assertEquals(Cooking.Kind.BROWN_RICE, Cooking.kind("Brown rice"))
        assertEquals(Cooking.Kind.POTATO, Cooking.kind("Maris Piper potatoes"))
        assertNull(Cooking.kind("Chicken soup"))
        assertNull(Cooking.kind("Ready salted crisps"))
        assertNull(Cooking.kind("Rice cakes"))
    }

    @Test fun labelBasis() {
        assertEquals(Cooking.Basis.COOKED, Cooking.labelBasis("Roast chicken slices", Cooking.Kind.POULTRY))
        assertEquals(Cooking.Basis.RAW, Cooking.labelBasis("Chicken breast", Cooking.Kind.POULTRY))
        assertEquals(Cooking.Basis.RAW, Cooking.labelBasis("Rice, white, raw", Cooking.Kind.RICE))
    }

    @Test fun cookedWeightTurnsIntoRaw() {
        // 144 g of grilled chicken was about 200 g raw.
        assertEquals(200.0, Cooking.labelGrams(144.0, Cooking.Basis.COOKED, Cooking.Basis.RAW, Cooking.Kind.POULTRY, Cooking.Method.GRILLED), 1e-9)
        // 250 g boiled rice was 100 g dry.
        assertEquals(100.0, Cooking.labelGrams(250.0, Cooking.Basis.COOKED, Cooking.Basis.RAW, Cooking.Kind.RICE, Cooking.Method.BOILED), 1e-9)
        // Weighed raw against a cooked label goes the other way.
        assertEquals(72.0, Cooking.labelGrams(100.0, Cooking.Basis.RAW, Cooking.Basis.COOKED, Cooking.Kind.POULTRY, Cooking.Method.ROASTED), 1e-9)
        // Same basis: nothing changes.
        assertEquals(150.0, Cooking.labelGrams(150.0, Cooking.Basis.RAW, Cooking.Basis.RAW, Cooking.Kind.FISH, Cooking.Method.FRIED), 1e-9)
    }

    @Test fun oil() {
        // A UK tablespoon (15 ml) of oil: 13.8 g fat, about 124 kcal.
        val o = Cooking.oil(15.0)
        assertEquals(13.8, o.fat, 1e-9)
        assertEquals(124.2, o.kcal, 1e-9)
    }
}
