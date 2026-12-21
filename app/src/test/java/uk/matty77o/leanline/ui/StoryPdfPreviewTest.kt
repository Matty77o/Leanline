package uk.matty77o.leanline.ui

import android.graphics.Bitmap
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.engine.DayData
import uk.matty77o.leanline.engine.LemyStory
import uk.matty77o.leanline.engine.TodayRings
import uk.matty77o.leanline.engine.WeekSummary
import uk.matty77o.leanline.insights.StoryPdf
import java.io.File

/** Fictional week ("Sam") rendered through the story PDF's pages, saved as pictures for checking. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class StoryPdfPreviewTest {
    @Test fun weeklyLetter() {
        val start = 20_000L
        val days = (0 until 14).map { i -> DayData(start + i, kcal = 1800.0 + (i % 4) * 180, protein = 90.0 + i, carbs = 210.0, sugars = 35.0 + (i % 5) * 9,
            fibre = 22.0, satFat = 18.0, salt = 5.0, fat = 62.0, steps = 6000 + (i % 6) * 1300, sleepH = 6.2 + (i % 3) * 0.6, weightKg = if (i % 2 == 0) 92.0 - i * 0.08 else null,
            targetKcal = 2000.0, dayOfWeek = ((i + 3) % 7) + 1, waterMl = 1600, exerciseMin = 20.0) }
        val w = WeekSummary.build(days, start + 7, start + 13, 120.0, days.take(7))
        val s = LemyStory.week(days, w, LemyStory.Context("Sam", 120.0, 2000, glucose = false, patterns = emptyList(), tips = emptyList(), focus = "SUGARS", focusTarget = 30.0))
        val pages = StoryPdf.preview(s, days.drop(7), "Sam", TodayRings.Metric.SUGARS, 30.0)
        assertTrue(pages.isNotEmpty())
        val dir = File("build/lemy-preview").apply { mkdirs() }
        pages.forEachIndexed { i, b -> File(dir, "v2-story-pdf-${i + 1}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
