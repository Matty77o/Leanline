package uk.matty77o.leanline.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.data.WeekPlanStore
import uk.matty77o.leanline.data.WorldRecipes
import java.io.File

/** Every built-in recipe loads from UK food data, and a sample week renders to pictures (attached to each release). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class WeekPlanRenderTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun everyRecipeHasRealNutrition() = runBlocking {
        val all = WorldRecipes.all(ctx)
        assertEquals("a recipe has an ingredient missing from CoFID", 74, all.size)
        all.forEach { r -> assertTrue(r.name, r.perPortion.kcal > 20 && r.steps.isNotEmpty()) }
        WorldRecipes.MEALS.forEach { m -> assertTrue(m, all.count { m in it.meals } >= 7) }
    }

    private fun has(all: List<WorldRecipes.Recipe>, name: String) = all.first { it.name == name }
    private fun dis(r: WorldRecipes.Recipe, vararg d: String) = uk.matty77o.leanline.data.PlanPeople.dislikes(r, d.toList())

    @Test fun dislikesUnderstandFoodGroups() = runBlocking {
        val all = WorldRecipes.all(ctx)
        // "fish" covers every fish, whatever the dish is called.
        listOf("Fish pie", "Cullen skink", "Baked salmon with roasted vegetables", "Tuna pasta salad",
            "Jacket potato with tuna and sweetcorn", "Kippers with poached eggs and toast", "Tomato and basil penne with tuna").forEach { assertTrue(it, dis(has(all, it), "fish")) }
        assertTrue(!dis(has(all, "Spaghetti bolognese"), "fish"))
        // Olive oil isn't olives; chickpeas aren't peas; black pepper isn't peppers; egg noodles aren't eggs.
        assertTrue(!dis(has(all, "Minestrone"), "olives"))
        assertTrue(dis(has(all, "Turkish breakfast plate (kahvaltı)"), "olives"))
        assertTrue(!dis(has(all, "Nohut salatası (chickpea salad)"), "peas"))
        assertTrue(dis(has(all, "Cottage pie"), "peas"))
        assertTrue(!dis(has(all, "Cullen skink"), "peppers"))
        assertTrue(dis(has(all, "Menemen (eggs with peppers and tomato)"), "peppers"))
        assertTrue(!dis(has(all, "Chicken noodle stir-fry"), "eggs"))
        assertTrue(dis(has(all, "Masala omelette"), "eggs"))
        assertTrue(dis(has(all, "Stovies"), "meat") && dis(has(all, "Haggis, neeps and tatties"), "red meat") && dis(has(all, "Fish pie"), "vegetarian"))
        assertTrue(dis(has(all, "Hellim toastie (halloumi and tomato)"), "cheese") && dis(has(all, "Porridge with banana and honey"), "dairy"))
        assertTrue(!dis(has(all, "Banana"), "mushrooms", "olives"))
        assertEquals(listOf("mushrooms", "fish", "olives"), uk.matty77o.leanline.data.PlanPeople.parse(" Mushrooms, fish and olives,, "))
    }

    @Test fun plannerNeverRepeatsAndRespectsDislikes() = runBlocking {
        val all = WorldRecipes.all(ctx)
        val sam = uk.matty77o.leanline.data.PlanPeople.Person("Sam Sample", listOf("fish", "mushrooms"), 2400)
        val alex = uk.matty77o.leanline.data.PlanPeople.Person("Alex Example", listOf("eggs", "olives"), 1800)
        repeat(20) { n ->
            val res = uk.matty77o.leanline.data.WeekPlanner.plan(all, WorldRecipes.CUISINES.toSet(), listOf(sam, alex), splitLunch = true,
                score = all.associate { it.name to java.util.Random(n.toLong() * 31 + it.name.hashCode()).nextDouble() }, monday = 20000)
            val names = res.days.flatMap { d -> d.meals.values.flatten().map { it.recipe.name } }
            assertEquals("repeats in week $n: " + names.groupBy { it }.filter { it.value.size > 1 }.keys, names.size, names.toSet().size)
            res.days.forEach { d -> d.meals.values.flatten().forEach { sv ->
                val who = if (sv.person == null) listOf(sam, alex) else listOf(sam, alex).filter { it.name == sv.person }
                who.forEach { p -> assertTrue("${p.name} got ${sv.recipe.name}", !uk.matty77o.leanline.data.PlanPeople.dislikes(sv.recipe, p.dislikes)) }
            } }
            res.days.forEach { d -> assertTrue(d.meals.keys.containsAll(WorldRecipes.MEALS)) }
            // Portions bring each person near their calories.
            res.days.forEach { d -> listOf("Sam Sample", "Alex Example").forEach { assertTrue(d.portionsOf(it) in 0.5..2.5) } }
        }
        assertEquals("1½", uk.matty77o.leanline.data.WeekPlanner.portionText(1.5))
        assertEquals(350.0, uk.matty77o.leanline.data.WeekPlanner.buyable(312.0), 0.01)
    }

    @Test fun renderSampleWeek() = runBlocking {
        val all = WorldRecipes.all(ctx)
        val monday = java.time.LocalDate.of(2030, 1, 7).toEpochDay()
        // Made-up people; nothing repeats in the week; lunches are one each.
        val used = mutableSetOf<String>()
        fun next(m: String) = all.first { m in it.meals && it.name !in used }.also { used += it.name }
        val days = (0 until 7).map { i -> WeekPlanStore.Day(monday + i, mapOf(
            "breakfast" to listOf(WeekPlanStore.Serving(null, next("breakfast"))),
            "lunch" to listOf(WeekPlanStore.Serving("Sam Sample", next("lunch")), WeekPlanStore.Serving("Alex Example", next("lunch"))),
            "dinner" to listOf(WeekPlanStore.Serving(null, next("dinner"))),
            "snack" to listOf(WeekPlanStore.Serving(null, next("snack"))))) }
        val plan = WeekPlanStore.Plan(monday, days, listOf("English", "Scottish", "Turkish"), false, people = listOf("Sam Sample", "Alex Example"))
        assertTrue(plan.split)
        WeekPlanStore.save(ctx, plan)
        assertEquals(plan.days.map { d -> d.meals.mapValues { (_, l) -> l.map { it.person to it.recipe.name } } },
            WeekPlanStore.load(ctx)!!.days.map { d -> d.meals.mapValues { (_, l) -> l.map { it.person to it.recipe.name } } })
        val dir = File("build/lemy-preview").apply { mkdirs() }
        var bmp: Bitmap? = null; var n = 0
        val pages = WeekPlanPdf.render(plan, listOf("Example oats" to "200 g", "Example eggs" to "480 g", "Example tomatoes" to "1.2 kg"),
            uk.matty77o.leanline.engine.Kitchen.Kit(oven = uk.matty77o.leanline.engine.Kitchen.Oven.FAN, hob = uk.matty77o.leanline.engine.Kitchen.Hob.INDUCTION,
                microwave = true, ninja = true, kettle = true), { p ->
            n = p
            bmp = Bitmap.createBitmap(WeekPlanPdf.PAGE_W * 2, WeekPlanPdf.PAGE_H * 2, Bitmap.Config.ARGB_8888)
            Canvas(bmp!!).apply { drawColor(Color.WHITE); scale(2f, 2f) }
        }, { File(dir, "weekplan-page-$n.png").outputStream().use { bmp!!.compress(Bitmap.CompressFormat.PNG, 100, it) } })
        assertTrue(pages >= 3)
    }
}
