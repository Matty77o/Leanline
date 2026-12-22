package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KitchenTest {
    private val ours = Kitchen.Kit(oven = Kitchen.Oven.FAN, hob = Kitchen.Hob.INDUCTION, hobMax = 9, microwave = true, ninja = true, kettle = true)

    @Test fun fanOvenTakesOffTwentyDegrees() =
        assertEquals("Roast the potatoes at 180°C fan for 45 minutes.", Kitchen.adapt("Roast the potatoes at 200°C for 45 minutes.", ours))

    @Test fun gasOvenUsesGasMarks() =
        assertTrue(Kitchen.adapt("Bake at 200°C for 20 minutes.", Kitchen.Kit(oven = Kitchen.Oven.GAS)).contains("gas mark 6"))

    @Test fun hobLevelsInOrder() {
        val s = Kitchen.adapt("Soften the onion in the oil, add the tomatoes and simmer 10 minutes.", ours)
        assertTrue(s, s.endsWith("(hob level 5–6, then level 3–4)."))
        assertTrue(Kitchen.adapt("Stir-fry the chicken.", ours).contains("level 7–8"))
        assertTrue(Kitchen.adapt("Simmer gently.", ours.copy(hobMax = 6)).contains("level 1–2"))
    }

    @Test fun noGrillOrToasterUsesTheNinja() {
        assertTrue(Kitchen.adapt("Grill the kippers for 4 to 5 minutes.", ours).contains("Ninja Combi's Grill"))
        assertTrue(Kitchen.adapt("Toast the bread.", ours).contains("no toaster"))
        assertEquals("Toast the bread.", Kitchen.adapt("Toast the bread.", ours.copy(toaster = true)))
        assertEquals("Toast in a dry pan until golden (hob level 5–6).", Kitchen.adapt("Toast in a dry pan or toastie maker until golden.", ours))
    }

    @Test fun kettleAndMicrowave() {
        assertTrue(Kitchen.adapt("Pour 150 ml boiling water over the couscous.", ours).contains("from the kettle"))
        assertTrue(Kitchen.adapt("Boil the potatoes until soft.", ours).contains("boil the water in the kettle first"))
        assertTrue(!Kitchen.adapt("Bake the potatoes at 200°C for an hour (or microwave for 8 minutes).", ours.copy(microwave = false)).contains("microwave"))
    }

    @Test fun nothingSetMeansUnchanged() = assertEquals("Grill at 200°C.", Kitchen.adapt("Grill at 200°C.", Kitchen.Kit()))

    @Test fun missingEquipment() {
        assertEquals(listOf("an oven"), Kitchen.missing(listOf("Bake at 200°C for 20 minutes."), Kitchen.Kit(hob = Kitchen.Hob.GAS)))
        assertTrue(Kitchen.missing(listOf("Bake at 200°C for 20 minutes."), Kitchen.Kit(ninja = true)).isEmpty())
    }

    @Test fun typedInEquipmentCounts() {
        val k = ours.copy(other = listOf("George Foreman grill", "Toaster"))
        assertEquals("Toast the bread.", Kitchen.adapt("Toast the bread.", k))
        assertTrue(!Kitchen.adapt("Grill the kippers.", k).contains("Ninja"))
        assertTrue(k.describe().contains("George Foreman grill"))
    }
}
