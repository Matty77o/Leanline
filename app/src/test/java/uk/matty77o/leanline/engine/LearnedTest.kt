package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearnedTest {
    private val monday = java.time.LocalDate.of(2030, 3, 4).toEpochDay()
    private val all = setOf("BREAKFAST", "LUNCH", "DINNER")

    @Test fun spotsMissedMeals() {
        val h = (0 until 28).map { Learned.DayLog(monday + it, 1800.0, all, 20 * 60) }
        val noLunch = Learned.DayLog(monday + 28, 1250.0, setOf("BREAKFAST", "DINNER"), 20 * 60)
        val m = Learned.missed(h + noLunch, noLunch, true)!!
        assertEquals(listOf("LUNCH"), m.missingMeals)
        assertTrue(m.looksIncomplete)
        // Today at 10am: lunch isn't due yet, so nothing to say.
        val morning = Learned.DayLog(monday + 28, 400.0, setOf("BREAKFAST"), 9 * 60)
        assertNull(Learned.missed(h + morning, morning, false, 10 * 60))
        // A normal day is fine.
        val ok = Learned.DayLog(monday + 28, 1750.0, all, 20 * 60)
        assertTrue(!Learned.missed(h + ok, ok, true)!!.looksIncomplete)
        assertEquals(setOf(monday + 28), Learned.incompleteDays(h + noLunch))
    }

    @Test fun learnsSaltWater() {
        val rnd = Random(3)
        val days = (0 until 40).map {
            val salt = rnd.nextDouble(3.0, 12.0); val carbs = rnd.nextDouble(120.0, 300.0)
            Learned.WeighDay(monday + it, 0.12 * (salt - 7.5) + 0.002 * (carbs - 210) + rnd.nextDouble(-0.1, 0.1), salt, carbs, 0.0, false)
        }
        val w = Learned.waterModel(days)!!
        assertEquals(0.12, w.perSaltG, 0.03)
        assertEquals(0.2, w.perCarbs100g, 0.08)
        assertNull(Learned.waterModel(days.take(10)))
    }

    @Test fun goalRange() {
        val weeks = listOf(0.6, 0.4, 0.9, 0.5, 0.7, 0.3, 0.6, 0.8)
        val r = Learned.rateRange(weeks)!!
        assertTrue(r.low < r.mid && r.mid < r.high)
        assertEquals(weeks.average(), r.mid, 0.06)
        assertNull(Learned.rateRange(listOf(0.5, 0.5)))
    }

    @Test fun stepForecast() {
        val h = (0L until 56L).associate { (monday + it) to if ((monday + it - monday) % 7 == 2L) 12000 else 6000 }
        assertEquals(12000, Learned.stepForecast(h, monday + 58)!!.steps) // a Wednesday
        assertEquals(6000, Learned.stepForecast(h, monday + 56)!!.steps)  // a Monday
    }

    @Test fun snackRisk() {
        val e = (0L until 56L).flatMap { d ->
            val day = monday + d
            val base = listOf(Learned.Eaten(day, 8 * 60, 400.0), Learned.Eaten(day, 13 * 60, 600.0), Learned.Eaten(day, 19 * 60, 700.0))
            if (java.time.LocalDate.ofEpochDay(day).dayOfWeek.value == 5) base + Learned.Eaten(day, 22 * 60, 450.0) else base
        }
        val r = Learned.snackRisks(e, monday + 56)
        assertEquals(5, r.first().dayOfWeek)
        assertEquals(21, r.first().fromHour)
        assertEquals(1, r.size)
    }

    @Test fun sleepLink() {
        val rnd = Random(9)
        val pairs = (0 until 30).map { val s = rnd.nextDouble(5.0, 9.0); s to 2600 - 120 * s + rnd.nextDouble(-60.0, 60.0) }
        val l = Learned.sleepLink(pairs)
        assertNotNull(l)
        assertTrue(l!!.extraKcal > 100)
        assertNull(Learned.sleepLink(pairs.map { it.first to 1800.0 + rnd.nextDouble(-50.0, 50.0) }))
    }

    @Test fun searchRerank() {
        val results = listOf(1L, 2L, 3L)
        val picks = mapOf("milk" to mapOf(3L to 4.0), "semi" to mapOf(2L to 1.0))
        assertEquals(listOf(3L, 1L, 2L), Learned.rerank(results, { it }, "milk", picks))
        assertEquals(listOf(1L, 2L, 3L), Learned.rerank(results, { it }, "bread", picks))
    }

    @Test fun runOut() {
        val used = (1..14).map { (monday + 14 - it) to 30.0 } // 30 g a day
        val r = Learned.runOut("Example oats", 75.0, used, monday + 14)!!
        assertEquals(30.0, r.perDay, 1e-9)
        assertEquals(2.5, r.daysLeft, 1e-9)
        assertNull(Learned.runOut("Example oats", null, used, monday + 14))
    }

    @Test fun glucoseWalks() {
        val rnd = Random(11)
        val meals = (0 until 40).map {
            val carbs = rnd.nextDouble(20.0, 80.0); val walk = if (it % 3 == 0) 15.0 else 0.0
            Learn.Meal(carbs, carbs * 0.3, 4.0, 15.0, 20.0, 13 * 60, 0.05 * carbs - 0.06 * walk + 0.5 + rnd.nextDouble(-0.1, 0.1), walk, 7.0)
        }
        val m = Learn.glucoseModel(meals)!!
        assertEquals(-0.9, m.walk15!!, 0.3)
    }

    @Test fun weatherSteps() {
        val rnd = Random(5)
        val wx = (0L until 90L).associate { (monday + it) to Learned.WeatherDay(rnd.nextDouble(2.0, 18.0), if (rnd.nextBoolean()) rnd.nextDouble(0.0, 6.0) else 0.0) }
        val steps = wx.mapValues { (_, w) -> (9000 - 800 * w.rainHours + rnd.nextDouble(-300.0, 300.0)).toInt() }
        val m = Learned.weatherSteps(steps, wx, monday + 90)!!
        assertEquals(-800.0, m.perRainHour, 200.0)
        // A wet day ahead gives a lower forecast than the usual.
        val ahead = wx + ((monday + 90) to Learned.WeatherDay(8.0, 5.0))
        val (f, adj) = Learned.stepForecastWithWeather(steps, ahead, monday + 90)!!
        assertTrue(adj < -2500)
        assertTrue(f.steps < 7000)
        // No weather: just the usual.
        assertEquals(0, Learned.stepForecastWithWeather(steps, emptyMap(), monday + 90)!!.second)
    }
}
