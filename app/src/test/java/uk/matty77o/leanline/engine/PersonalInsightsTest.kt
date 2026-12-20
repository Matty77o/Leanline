package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Patterns, data tips and Lemy's stories, on made-up days for a fictional person ("Sam Sample", 2030). */
class PersonalInsightsTest {
    private val start = java.time.LocalDate.of(2030, 3, 4).toEpochDay()

    private fun sample(): List<DayData> = (0 until 28).map { i ->
        val dow = (i % 7) + 1
        val prevShort = (i - 1) % 4 == 0
        val steps = if (i % 3 == 0) 9500 else 4200
        val snack = 150.0 + (if (prevShort) 250 else 0) + (if (steps < 5000) 150 else 0)
        DayData(start + i, 1800.0 + snack + (if (dow >= 6) 400 else 0) + (if (prevShort) 200 else 0), protein = if (i % 2 == 0) 95.0 else 70.0, fibre = 18.0,
            lateKcal = if (i % 3 == 1) 600.0 else 80.0, snackKcal = snack, breakfastProtein = if (i % 2 == 0) 25.0 else 6.0,
            kcalByHour = mapOf(15 to snack * 0.7), steps = steps, sleepH = if (i % 4 == 0) 5.8 else 7.4, waterMl = if (i % 2 == 0) 1700 else 800,
            exerciseMin = if (i % 3 == 0) 30.0 else 0.0, weightKg = 80.0 - i * 0.05, lowMoods = if (i % 5 == 0) 1 else 0, moodCheckins = 3,
            targetKcal = 2000.0, dayOfWeek = dow, tirPct = if (steps > 8000) 78.0 else 64.0, glucoseMean = 7.5)
    }

    @Test fun findsBuiltInPatterns() {
        val ids = Patterns.find(sample(), glucose = false).map { it.id }
        assertTrue(ids.toString(), "sleep_kcal" in ids)
        assertTrue("weekend" in ids)
        assertTrue("steps_snacks" in ids)
        assertFalse("glucose patterns only when relevant", ids.any { it == "steps_tir" || it == "late_glucose" })
        assertTrue("steps_tir" in Patterns.find(sample(), glucose = true).map { it.id })
    }

    @Test fun needsEnoughDays() = assertTrue(Patterns.find(sample().take(4), glucose = true).isEmpty())

    @Test fun tipsComeFromTheNumbers() {
        val days = sample()
        val tips = DataTips.make(days.takeLast(14), 128.0, Patterns.find(days, false), days.last())
        val prot = tips.first { it.id == "d_prot_morning" }
        assertTrue(prot.text, prot.text.contains("128 g"))
        assertNotNull(DataTips.pick(tips, LemyTips.Slot.MORNING, emptyList(), 1))
        assertTrue(tips.none { it.text.contains("insulin", ignoreCase = true) })
    }

    @Test fun storiesUseRealNumbersAndNoTreatmentAdvice() {
        val days = sample()
        val ps = Patterns.find(days, true)
        val c = LemyStory.Context("Sam Sample", 128.0, 2000, 10_000, true, ps, DataTips.make(days.takeLast(14), 128.0, ps, days.last()))
        val today = start + 27
        val m = LemyStory.morning(days, today, c)
        val e = LemyStory.evening(days, today, c)
        val w = LemyStory.week(days, WeekSummary.build(days, today - 6, today, 128.0, days), c)
        assertEquals(LemyStory.Tone.WELCOME, m.pages.first().tone); assertEquals(LemyStory.Tone.OUTRO, e.pages.last().tone)
        assertTrue(w.pages.any { it.tone == LemyStory.Tone.GLUCOSE && it.body.contains("diabetes team") })
        assertTrue(w.pages.first().stat == "7/7")
        val all = (m.pages + e.pages + w.pages).joinToString(" ") { it.body + it.bullets.joinToString() }
        assertFalse(all.contains("dose", ignoreCase = true))
        val noGlucose = LemyStory.week(days, WeekSummary.build(days, today - 6, today, 128.0, days), c.copy(glucose = false))
        assertTrue(noGlucose.pages.none { it.tone == LemyStory.Tone.GLUCOSE })
    }

    @Test fun emptyDataStillMakesAKindStory() {
        val empty = (0 until 7).map { DayData(start + it, null, dayOfWeek = it + 1) }
        val c = LemyStory.Context(null, 120.0, null, 10_000, false, emptyList(), emptyList())
        val s = LemyStory.evening(empty, start + 6, c)
        assertTrue(s.pages.any { it.headline == "You showed up" })
    }

    @Test fun bigRingFocusLeadsTipsAndStories() {
        val days = sample().map { it.copy(sugars = 45.0) }
        val tips = DataTips.make(days.takeLast(14), 128.0, emptyList(), days.last(), mapOf("SUGARS" to 30.0), "SUGARS")
        assertEquals("d_sugar", tips.first().id)
        assertEquals(LemyTips.Slot.ANY, tips.first().slot)
        val c = LemyStory.Context("Sam Sample", 128.0, 2000, 10_000, false, emptyList(), tips, focus = "SUGARS", focusTarget = 30.0)
        val food = LemyStory.evening(days, start + 27, c).pages.first { it.tone == LemyStory.Tone.FOOD }
        assertEquals("15 g sugar over", food.headline)
        assertEquals("45 g", food.stat)
    }
}
