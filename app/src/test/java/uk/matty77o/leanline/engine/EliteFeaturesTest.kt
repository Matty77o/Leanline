package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class EliteFeaturesTest {
    // ---------- plan import ----------
    @Test fun readsAPlanWithDaysMealsAndAShoppingList() {
        val text = """
            Meal plan w/c 21 Dec
            Monday
            Breakfast: Porridge with banana
            Dinner - Chicken stir fry
            Tue 22 Dec
            Lunch
            • Tomato soup
            • Wholemeal roll
            Tea: Spaghetti bolognese
            Sunday
            Sunday roast
            Shopping list
            Sainsbury's British Chicken Breast Fillets 640g £5.50
            2 x Sainsbury's Semi-Skimmed Milk 2.27L
            Tea bags
            Sunflower oil 1L
            Bananas x5
            Total £23.40
        """.trimIndent()
        val r = PlanParse.parse(text)
        assertEquals(listOf(
            PlanParse.PlannedDish(DayOfWeek.MONDAY, PlanParse.MealSlot.BREAKFAST, "Porridge with banana"),
            PlanParse.PlannedDish(DayOfWeek.MONDAY, PlanParse.MealSlot.DINNER, "Chicken stir fry"),
            PlanParse.PlannedDish(DayOfWeek.TUESDAY, PlanParse.MealSlot.LUNCH, "Tomato soup"),
            PlanParse.PlannedDish(DayOfWeek.TUESDAY, PlanParse.MealSlot.LUNCH, "Wholemeal roll"),
            PlanParse.PlannedDish(DayOfWeek.TUESDAY, PlanParse.MealSlot.DINNER, "Spaghetti bolognese"),
            PlanParse.PlannedDish(DayOfWeek.SUNDAY, PlanParse.MealSlot.DINNER, "Sunday roast")), r.dishes)
        val names = r.shopping.map { it.name }
        assertTrue(names.toString(), "Tea bags" in names && "Sunflower oil 1L" in names && "Bananas" in names)
        assertEquals(640.0, r.shopping.first { it.name.startsWith("Sainsbury's British") }.packGrams!!, 1e-9)
        val milk = r.shopping.first { it.name.contains("Milk") }
        assertEquals(2, milk.qty); assertEquals(2270.0, milk.packGrams!!, 1e-6)
        assertEquals(5, r.shopping.first { it.name == "Bananas" }.qty)
        assertTrue(names.none { it.startsWith("Total") })
    }

    @Test fun packSizes() {
        assertEquals(1320.0, PlanParse.packGrams("Coke Zero 4 x 330ml")!!, 1e-9)
        assertEquals(1500.0, PlanParse.packGrams("Potatoes 1.5kg")!!, 1e-9)
        assertNull(PlanParse.packGrams("Tea bags"))
    }

    @Test fun csvWithColumns() {
        val csv = "Day,Meal,Item,Qty\nMonday,Lunch,Chicken salad,1\nMonday,Dinner,Fish pie,1\nTuesday,Dinner,Chilli,1"
        val r = PlanParse.parse(PlanParse.csvToText(csv))
        assertEquals(3, r.dishes.size)
        assertEquals(PlanParse.PlannedDish(DayOfWeek.MONDAY, PlanParse.MealSlot.LUNCH, "Chicken salad"), r.dishes[0])
        val shopOnly = PlanParse.parse(PlanParse.csvToText("Product,Quantity,Price\nMilk 2L,2,£1.65\nBread 800g,1,£1.20"))
        assertEquals(2, shopOnly.shopping.size); assertEquals(2, shopOnly.shopping[0].qty)
    }

    @Test fun htmlOrderEmail() {
        val html = "<html><style>.x{}</style><body><h2>Your order</h2><table><tr><td>Sainsbury's Lean Beef Mince 500g</td><td>1</td><td>&pound;3.50</td></tr>" +
            "<tr><td>Hovis Wholemeal 800g</td><td>1</td><td>&pound;1.40</td></tr></table></body></html>"
        val r = PlanParse.parse(PlanParse.htmlToText(html))
        assertTrue(r.shopping.map { it.name }.toString(), r.shopping.any { it.name.startsWith("Sainsbury's Lean Beef Mince 500g") })
        assertTrue(r.shopping.none { it.name.contains("{") })
    }

    // ---------- snack habits ----------
    private val monday = LocalDate.of(2026, 11, 30).toEpochDay()   // a Monday

    @Test fun findsAWeekdayAfternoonSnackHabit() {
        val today = monday + 28
        val logged = (monday until today).toSet()
        val snacks = (monday until today).filter { !SnackPattern.isWeekend(it) && it % 3 != 0L }.map {
            SnackPattern.Snack(it, 15 * 60 + (it % 4).toInt() * 10, if (it % 2 == 0L) "Jelly beans" else "Crisps", 150.0)
        } + SnackPattern.Snack(monday + 5, 22 * 60, "Toast", 200.0)
        val h = SnackPattern.habits(snacks, logged, today)
        assertEquals(1, h.size)
        assertTrue(!h[0].weekend && h[0].minuteOfDay in 900..930)
        val next = SnackPattern.nextNudge(h, today, 14 * 60)
        assertNotNull(next); assertEquals(today, next!!.first)
        assertNull(SnackPattern.nextNudge(emptyList(), today, 0))
    }

    @Test fun oneOffSnacksAreNotAHabit() {
        val today = monday + 28
        val snacks = listOf(SnackPattern.Snack(monday, 600, "Biscuit", 80.0), SnackPattern.Snack(monday + 8, 610, "Biscuit", 80.0))
        assertTrue(SnackPattern.habits(snacks, (monday until today).toSet(), today).isEmpty())
    }

    // ---------- glucose per food ----------
    @Test fun foodGlucoseUsesPeakWithinTwoHours() {
        val t0 = 1_000_000_000L
        val cgm = (0..30).map { FoodGlucose.Reading(t0 - 10 * 60_000L + it * 5 * 60_000L, if (it < 3) 5.0 else 5.0 + minOf(it - 2, 8) * 0.4) }
        val s = FoodGlucose.summarise(listOf(FoodGlucose.Time(t0, false)), cgm)!!
        assertEquals(5.0, s.avgBefore, 1e-9)
        assertEquals(8.2, s.avgPeak, 1e-9)
        assertNull(FoodGlucose.summarise(listOf(FoodGlucose.Time(t0 + 10 * 3_600_000L, false)), cgm))
    }

    // ---------- achievements ----------
    @Test fun streaksAndBadges() {
        val t = 100L
        assertEquals(Achievements.Streak(3, 5), Achievements.streak(setOf(90, 91, 92, 93, 94, 97, 98, 99), t))
        assertEquals(4, Achievements.streak(setOf(97L, 98, 99, 100), t).current)
        val s = Achievements.Stats(t, (80L..100L).toSet(), emptySet(), emptySet(), 12, 0, emptySet(), 1.2, 0, 1, 0, emptySet(), 7.4)
        val b = Achievements.badges(s).associateBy { it.id }
        assertTrue(b.getValue("log14").earned); assertTrue(!b.getValue("log30").earned)
        assertTrue(b.getValue("kg1").earned); assertTrue(!b.getValue("goal").earned)
        assertTrue(b.getValue("lock10").earned); assertTrue(b.getValue("tape").earned)
        assertTrue("kg10" !in b)
    }

    // ---------- progress photo feedback ----------
    private val goodWeek = PhotoFeedback.Habits(1900.0, 1950.0, 9000.0, 120.0, 130.0, 7, 1.0)

    @Test fun measuresTheWaistFromTheOutline() {
        // 10 wide, 3 rows: body 6 px wide, then 4 (waist), then 6. Arms on row 0 are a separate run and ignored.
        val w = 12
        val mask = FloatArray(w * 3)
        fun fill(row: Int, from: Int, to: Int) { for (x in from..to) mask[row * w + x] = 1f }
        fill(0, 3, 8); fill(0, 0, 1); fill(1, 4, 7); fill(2, 3, 8)
        assertEquals(6, PhotoFeedback.runWidth(mask, w, 0, 5))
        assertEquals(4, PhotoFeedback.narrowest(mask, w, 3, 0, 2, 5))
    }

    @Test fun firstPhotoIsTheBefore() {
        val f = PhotoFeedback.feedback(PhotoFeedback.Metrics(0.8, 0.3, 0.5, 1.0, true, true, 100), null, null, goodWeek)
        assertTrue(f.progress!!.contains("first one"))
        assertTrue(f.photo.single().startsWith("Good photo"))
        assertTrue(f.next.single().contains("spot on"))
    }

    @Test fun spotsProgressAndBadFraming() {
        val first = PhotoFeedback.Metrics(0.80, 0.30, 0.50, 1.0, true, true, 100)
        val now = PhotoFeedback.Metrics(0.76, 0.36, 0.75, 7.0, false, true, 140)
        val f = PhotoFeedback.feedback(now, first, first, goodWeek.copy(avgKcal7 = 2300.0, avgSteps7 = 4000.0))
        assertEquals(-0.05, f.changePct!!, 1e-9)
        assertTrue(f.progress!!.contains("5% narrower"))
        assertTrue(f.photo.any { it.contains("closer to") } && f.photo.any { it.contains("wonk") } && f.photo.any { it.contains("head to toe") } && f.photo.any { it.contains("light") })
        assertTrue(f.next.any { it.contains("350 kcal") } && f.next.any { it.contains("4000") })
    }

    @Test fun tooSoonToCompare() {
        val first = PhotoFeedback.Metrics(0.80, 0.30, 0.50, 1.0, true, true, 100)
        val f = PhotoFeedback.feedback(first.copy(epochDay = 105), first, first, goodWeek)
        assertTrue(f.progress!!.contains("Too soon"))
    }

    @Test fun waterShowsExactLitres() {
        assertEquals("1.75", uk.matty77o.leanline.ui.screens.litres(1750))
        assertEquals("2", uk.matty77o.leanline.ui.screens.litres(2000))
        assertEquals("0.25", uk.matty77o.leanline.ui.screens.litres(250))
        assertEquals("1.5", uk.matty77o.leanline.ui.screens.litres(1500))
    }

    @Test fun liveIconQuarters() {
        val L = uk.matty77o.leanline.LiveIcon
        assertEquals("p0", L.stateFor(100.0, 2000.0))
        assertEquals("p25", L.stateFor(500.0, 2000.0))
        assertEquals("p50", L.stateFor(1000.0, 2000.0))
        assertEquals("p75", L.stateFor(1500.0, 2000.0))
        assertEquals("p100", L.stateFor(1990.0, 2000.0))
        assertEquals("over", L.stateFor(2200.0, 2000.0))
    }
}
