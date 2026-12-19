package uk.matty77o.leanline.lemy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws Lemy in every mood to PNGs (build/lemy-preview) so his look can be checked without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi", application = android.app.Application::class)
class LemyRenderTest {
    private fun render(v: View, name: String) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val bmp = Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.rgb(245, 245, 247)); v.draw(c)
        val dir = File("build/lemy-preview").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun drawAllMoods() {
        try {
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            Mood.entries.forEach { m ->
                val v = LemyView(ctx); v.mood = m; v.showInstantly(); render(v, "lemy-${m.name.lowercase()}")
            }
            listOf(Mood.ANGRY, Mood.WORRIED, Mood.PROUD).forEach { m ->
                val v = LemyView(ctx); v.cave = false; v.mood = m; v.showInstantly()
                v.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, 400, 400)
                val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp); c.drawColor(Color.rgb(74, 38, 32)); v.draw(c)
                File(File("build/lemy-preview").apply { mkdirs() }, "lemy-nocave-${m.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val half = LemyView(ctx); half.emerge()
            render(half, "lemy-emerging-start")
            val stage = LemyStage(ctx)
            stage.lemy.showInstantly()
            stage.say(Line("Lightest ones I can see: Grilled Chicken Wrap (420), Chicken Salad (260). Big Tasty Meal is 1,150 kcal. That's not a meal, that's a lifestyle.", Mood.CHEEKY))
            stage.bubble.alpha = 1f
            render(stage, "lemy-speech")
        } catch (e: Throwable) {
            Assume.assumeNoException("Native graphics not available here", e)
        }
    }
}
