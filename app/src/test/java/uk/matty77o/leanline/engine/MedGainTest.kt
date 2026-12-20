package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Fictional weights and generic example medicines. */
class MedGainTest {
    private val today = 20_000L
    private fun rising(from: Long) = (0..120).map { d -> val day = today - 120 + d
        val kg = 90.0 + (if (day >= from) (day - from) * 0.03 else 0.0); TrendPoint(day, kg, kg) }

    @Test fun noticesGainAfterStarting() {
        val start = java.time.LocalDate.ofEpochDay(today - 70).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        val a = MedGain.assess(MedWeight.entries("Mirtazapine 15 mg at night (since $start)"), rising(today - 70), 0.5, today, HealthProfile(), false)
        assertNotNull(a); assertEquals(150.0, a!!.extraKcal, 0.0)
    }

    @Test fun noCalorieCutWithInsulin() {
        val start = java.time.LocalDate.ofEpochDay(today - 70).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        val a = MedGain.assess(MedWeight.entries("Mirtazapine 15 mg (since $start), Lantus"), rising(today - 70), 0.5, today, HealthProfile(), true)
        assertEquals(0.0, a!!.extraKcal, 0.0)
    }

    @Test fun quietWithoutStartDateOrGain() {
        assertNull(MedGain.assess(MedWeight.entries("Mirtazapine 15 mg"), rising(today - 70), 0.5, today, HealthProfile(), false))
        val start = java.time.LocalDate.ofEpochDay(today - 70).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        val flat = (0..120).map { d -> TrendPoint(today - 120 + d, 90.0 - d * 0.07, 90.0 - d * 0.07) }
        assertNull(MedGain.assess(MedWeight.entries("Mirtazapine (since $start)"), flat, 0.5, today, HealthProfile(), false))
    }
}
