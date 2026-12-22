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
        assertEquals("a recipe has an ingredient missing from CoFID", 65, all.size)
        all.forEach { r -> assertTrue(r.name, r.perPortion.kcal > 20 && r.steps.isNotEmpty()) }
        WorldRecipes.MEALS.forEach { m -> assertTrue(m, all.count { m in it.meals } >= 7) }
    }

    @Test fun dislikesAreAvoided() = runBlocking {
        val all = WorldRecipes.all(ctx)
        val pie = all.first { it.name == "Fish pie" }
        assertTrue(uk.matty77o.leanline.data.PlanPeople.dislikes(pie, listOf("fish")))
        assertTrue(uk.matty77o.leanline.data.PlanPeople.dislikes(all.first { it.name.startsWith("Menemen") }, uk.matty77o.leanline.data.PlanPeople.parse("Tomatoes, eggs")))
        assertTrue(!uk.matty77o.leanline.data.PlanPeople.dislikes(all.first { it.name == "Banana" }, listOf("mushrooms", "olives")))
        assertEquals(listOf("mushrooms", "fish"), uk.matty77o.leanline.data.PlanPeople.parse(" Mushrooms, fish ,, "))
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
        val pages = WeekPlanPdf.render(plan, listOf("Example oats" to "200 g", "Example eggs" to "480 g", "Example tomatoes" to "1.2 kg"), { p ->
            n = p
            bmp = Bitmap.createBitmap(WeekPlanPdf.PAGE_W * 2, WeekPlanPdf.PAGE_H * 2, Bitmap.Config.ARGB_8888)
            Canvas(bmp!!).apply { drawColor(Color.WHITE); scale(2f, 2f) }
        }, { File(dir, "weekplan-page-$n.png").outputStream().use { bmp!!.compress(Bitmap.CompressFormat.PNG, 100, it) } })
        assertTrue(pages >= 3)
    }
}
