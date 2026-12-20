package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.matty77o.leanline.lemy.LemyChat

/** Sleep coach, CGM notification parsing, falling-sugar wording, snack swaps, Ask Lemy and Lemy Tips. Example data only. */
class FocusFeaturesTest {
    @Test fun sleepCoachStepsFifteenMinutesAndHoldsWhenLate() {
        var p = SleepCoach.start(2 * 60, 14 * 60, 23 * 60, 8 * 60, 100)
        p = SleepCoach.advance(p, 101, null)
        assertEquals("01:45", SleepCoach.hhmm(p.bed)); assertEquals("13:45", SleepCoach.hhmm(p.wake))
        val held = SleepCoach.advance(p, 102, p.bed + 45)
        assertEquals(p.bed, held.bed)
        var q = p; for (d in 103L..200L) q = SleepCoach.advance(q, d, null)
        assertTrue(q.reachedGoal); assertEquals("23:00", SleepCoach.hhmm(q.bed)); assertEquals("08:00", SleepCoach.hhmm(q.wake))
    }

    @Test fun parsesCgmNotificationText() {
        assertEquals(6.2, GlucoseWatch.parse("6.2 mmol/L ↘", null)!!.mmol, 0.001)
        // Insulin and percentages in the same notification are ignored.
        assertEquals(11.4, GlucoseWatch.parse("Auto mode ON 0.8 U/h", "11.4 ↑")!!.mmol, 0.001)
        assertNull(GlucoseWatch.parse("Auto mode", "Sensor warm-up"))
    }

    @Test fun fallingSugarUsesOwnPlanOnly() {
        val now = 1_900_000_000_000L
        val readings = (0..5).map { now - (5 - it) * 300_000L to 6.0 - it * 0.6 }
        val t = GlucoseWatch.trend(readings)!!
        assertTrue(t.falling && t.fast)
        val msg = GlucoseWatch.fallingMessage(t, 0.0, GlucoseWatch.HypoPlan("Example fast option", "Example slow option"))!!
        assertTrue(msg, msg.contains("Example fast option"))
        val noPlan = GlucoseWatch.fallingMessage(t, 0.0, null)!!
        assertTrue(noPlan, !Regex("\\d+ ?g\\b").containsMatchIn(noPlan))   // never invents an amount
        assertTrue(!msg.contains("about 0 min"))
    }

    @Test fun swapsPickLighterSnackInStock() {
        val wanted = SnackAdvisor.Snack("Example chocolate bar", 45.0, 240.0, 26.0, 25.0)
        val stock = listOf(SnackAdvisor.Snack("Example mini chocolate", 18.0, 95.0, 10.0, 10.0, "cupboard"),
            SnackAdvisor.Snack("Example big cake", 80.0, 350.0, 45.0, 30.0, "cupboard"))
        val s = SnackAdvisor.swaps(wanted, stock)
        assertEquals("Example mini chocolate", s.first().name)
        assertTrue(s.none { it.name == "Example big cake" })
    }

    @Test fun askLemySuggestsSwapAndSaysBye() {
        val wanted = SnackAdvisor.Snack("Example chocolate bar", 45.0, 240.0, 26.0, 25.0)
        val stock = listOf(SnackAdvisor.Snack("Example mini chocolate", 18.0, 95.0, 10.0, 10.0, "cupboard"))
        val r = LemyChat.reply("I want a chocolate bar", wanted, stock, null, null)
        assertTrue(r.text, r.text.contains("Example mini chocolate"))
        assertNotNull(LemyChat.reply("ok thanks bye", null, stock, null, null).text)
    }

    @Test fun tipsFitTheTimeAndTheProfile() {
        assertTrue(LemyTips.count() >= 100)
        assertEquals(LemyTips.Slot.BEDTIME, LemyTips.slotAt(22 * 60 + 15, 23 * 60))
        assertEquals(LemyTips.Slot.MORNING, LemyTips.slotAt(9 * 60 + 40, 23 * 60))
        val sugar = LemyTips.focusTopics(weight = false, sugar = true, sleep = true)
        // Someone on insulin never gets "don't eat before bed" style tips.
        repeat(100) { assertTrue(LemyTips.pick(LemyTips.Slot.BEDTIME, sugar, true, emptyList(), it.toLong())!!.notWithInsulin.not()) }
        val seen = mutableListOf<Int>()
        repeat(12) { seen += LemyTips.pick(LemyTips.Slot.MORNING, LemyTips.focusTopics(true, false, false), false, seen, it * 3L)!!.id }
        assertEquals(12, seen.toSet().size)
    }

    @Test fun moodCheckSuggestsMovementAndChecksOutside() {
        val (text, move) = MoodCoach.assess(MoodCoach.Mood.STRESSED, MoodCoach.Slot.AFTERNOON)
        assertTrue(text.isNotBlank())
        assertTrue(move.outside)
        // Steps alone don't count for an outside stroll: GPS has to show real distance.
        assertEquals(false, MoodCoach.done(move, 2000, null))
        assertEquals(false, MoodCoach.done(move, 2000, 50.0))
        assertEquals(true, MoodCoach.done(move, 900, 600.0))
        // Late evening stays indoors.
        MoodCoach.Mood.entries.forEach { assertTrue(!MoodCoach.assess(it, MoodCoach.Slot.EVENING).second.outside) }
        val indoor = MoodCoach.HOUSE
        assertEquals(true, MoodCoach.done(indoor, 500, null)); assertEquals(false, MoodCoach.done(indoor, 100, null)); assertNull(MoodCoach.done(indoor, null, null))
        assertEquals(MoodCoach.Slot.EVENING, MoodCoach.slotFor(22 * 60))
        assertTrue(MoodCoach.GIVE_UP.contains("avoid the snacks") && MoodCoach.GIVE_UP.contains("out loud"))
    }

    @Test fun weighContextRoundTripsAndWeightsTheTrend() {
        val clean = WeighContext(true, true, WeighContext.Clothes.NONE)
        assertTrue(clean.clean); assertEquals(1.0, clean.trendWeight(false), 1e-9)
        assertEquals(clean, WeighContext.decode(clean.encode()))
        assertEquals(0.5, WeighContext(false, true, WeighContext.Clothes.LIGHT).trendWeight(true), 1e-9)
        assertEquals(0.75, WeighContext(true, false, WeighContext.Clothes.DRESSED).trendWeight(false), 1e-9)
        assertEquals(1.0, WeighContext.decode(null).trendWeight(false), 1e-9)   // older readings unchanged
        assertNull(WeighContext().encode())
    }
}
