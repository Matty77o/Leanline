package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lemy's glucose comments, on made-up readings. Never treatment amounts or insulin. */
class GlucoseCoachTest {
    private val now = 1_900_000_000_000L
    private fun series(vararg v: Double) = v.mapIndexed { i, x -> now - (v.size - 1 - i) * 5 * 60_000L to x }
    private val pasta = GlucoseCoach.Meal("Example pasta", 65.0, 70, "Lunch")

    private fun noTreatment(a: GlucoseCoach.Advice?) {
        val t = a!!.text.lowercase()
        assertFalse(t, Regex("""\b\d+\s*(u|units)\b""").containsMatchIn(t))
        assertFalse(t, t.contains("bolus") || t.contains("correction dose") || t.contains("take insulin"))
    }

    @Test fun lowUsesTheirOwnPlan() {
        val a = GlucoseCoach.assess(series(4.6, 4.2, 3.7), "SingleDown", emptyList(), GlucoseWatch.HypoPlan("Example plan from my team", ""), now)
        assertEquals(GlucoseCoach.Kind.LOW, a!!.kind); assertTrue(a.text.contains("Example plan from my team")); noTreatment(a)
    }

    @Test fun fallingFromTheArrowAlone() {
        val a = GlucoseCoach.assess(series(5.2), "DoubleDown", emptyList(), null, now)
        assertEquals(GlucoseCoach.Kind.FALLING, a!!.kind); assertTrue(a.text.contains("hypo plan"))
    }

    @Test fun highAfterMealNamesTheMeal() {
        val a = GlucoseCoach.assess(series(7.5, 8.6, 9.8, 11.2), "SingleUp", listOf(pasta), null, now)
        assertEquals(GlucoseCoach.Kind.HIGH_AFTER_MEAL, a!!.kind)
        assertTrue(a.text.contains("Example pasta") && a.text.contains("65 g")); noTreatment(a)
    }

    @Test fun risingWithNothingLogged() =
        assertEquals(GlucoseCoach.Kind.RISING_NO_FOOD, GlucoseCoach.assess(series(6.0, 7.0, 8.1), "SingleUp", emptyList(), null, now)!!.kind)

    @Test fun steadyAfterMealIsPraised() {
        val a = GlucoseCoach.assess(series(6.4, 6.3, 6.4, 6.4), "Flat", listOf(pasta.copy(minutesAgo = 125)), null, now)
        assertEquals(GlucoseCoach.Kind.STEADY_AFTER_MEAL, a!!.kind)
    }

    @Test fun longHighPointsToTheirTeam() {
        val a = GlucoseCoach.assess((0..24).map { now - (24 - it) * 5 * 60_000L to 15.0 }, "Flat", emptyList(), null, now)
        assertEquals(GlucoseCoach.Kind.HIGH_LONG, a!!.kind); assertTrue(a.text.contains("diabetes team")); noTreatment(a)
    }

    @Test fun staleSaysNothing() = assertNull(GlucoseCoach.assess(listOf(now - 40 * 60_000L to 6.0), "Flat", emptyList(), null, now))

    @Test fun readsCamApsLayoutText() {
        // What CamAPS FX's own notification layout contains (title and text fields are empty).
        val r = GlucoseWatch.parse("", "", listOf("CamAPS FX", "Auto mode", "On", "4.3", "mmol/L").joinToString(" "))
        assertEquals(4.3, r!!.mmol, 0.001)
    }

    @Test fun camApsLayoutFromTheRealPhone() {
        // Exactly what Leanline saw in CamAPS FX's layout: with a number, and with "---" during a sensor gap.
        assertEquals(6.8, GlucoseWatch.parse("Auto mode On CamAPS FX Auto mode On 6.8 mmol/L Sensor trend")!!.mmol, 0.001)
        assertNull(GlucoseWatch.parse("Auto mode On CamAPS FX Auto mode On --- mmol/L Sensor trend"))
    }
}
