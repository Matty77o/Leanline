package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** Medicine names here are generic examples, not anyone's real list. */
class MedWeightTest {
    @Test fun splitsListsAndDropsDoses() = assertEquals(listOf("lamotrigine", "humalog", "lantus", "metformin", "sertraline"),
        MedWeight.names("Lamotrigine 100mg twice daily, Humalog; Lantus 20 units at night / metformin MR 1g and Sertraline (50mg)"))

    @Test fun builtInEvidence() {
        val i = MedWeight.offline(listOf("lantus", "mirtazapine", "metformin", "lamotrigine", "something-else"))
        assertEquals(listOf(MedWeight.Effect.GAIN, MedWeight.Effect.GAIN, MedWeight.Effect.LOSS, MedWeight.Effect.NEUTRAL, MedWeight.Effect.UNKNOWN), i.map { it.effect })
    }

    @Test fun readsLabels() {
        assertEquals(MedWeight.Effect.LOSS, MedWeight.fromLabel("weight loss and decreased appetite were reported. Angioedema.").first)
        assertEquals(MedWeight.Effect.GAIN, MedWeight.fromLabel("Peripheral oedema and weight increased").first)
        assertEquals(MedWeight.Effect.FLUID, MedWeight.fromLabel("peripheral edema").first)
        assertEquals(MedWeight.Effect.UNKNOWN, MedWeight.fromLabel("headache, dizziness, angioedema").first)
    }
}
