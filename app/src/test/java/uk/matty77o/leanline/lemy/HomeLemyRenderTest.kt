package uk.matty77o.leanline.lemy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws the Plus home-screen Lemy for each ring state (plain and dressed up) into build/lemy-preview. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class HomeLemyRenderTest {
    @Test fun drawsEveryRingState() {
        val dressed = LemyLook(wear = LemyItem(LemyOutfit.VIKING), face = LemyItem(LemyOutfit.HEART_GLASSES), name = "Biscuit")
        val states = listOf("p0", "p25", "p50", "p75", "p100", "over")
        val sheet = Bitmap.createBitmap(6 * 220, 2 * 220, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(Color.rgb(240, 240, 244))
        listOf(LemyLook(), dressed).forEachIndexed { row, look ->
            states.forEachIndexed { i, st ->
                val b = HomeLemy.icon(look, st)
                assertEquals(432, b.width)
                c.drawBitmap(Bitmap.createScaledBitmap(b, 200, 200, true), i * 220f + 10f, row * 220f + 10f, null)
            }
        }
        val dir = File("build/lemy-preview").apply { mkdirs() }
        File(dir, "home-lemy.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
