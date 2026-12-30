package uk.matty77o.leanline.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.ui.screens.GpColors
import uk.matty77o.leanline.ui.screens.GpPages
import java.io.File

/** Renders each "Show my GP" page from the made-up sample report, for checking how it looks. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class GpViewPreviewTest {
    // The app sets this at start-up; the tests use a plain Application, so set it here to draw Lemy's real icon.
    @org.junit.Before fun logo() { uk.matty77o.leanline.report.DoctorReport.appContext = androidx.test.core.app.ApplicationProvider.getApplicationContext() }

    @Test fun pages() {
        val d = uk.matty77o.leanline.report.ReportRenderTest().sample()
        val dir = File("build/lemy-preview").apply { mkdirs() }
        for (page in 0 until 8) {
            try {
                val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
                val view = androidx.compose.ui.platform.ComposeView(activity)
                activity.setContentView(view)
                view.setContent { LeanTheme { CompositionLocalProvider(LocalNav provides Nav(), LocalReducedMotion provides true) {
                    Box(Modifier.fillMaxSize().background(GpColors.bg)) { GpPages(d, "Sam Sample", onClose = {}, startPage = page) } } } }
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                val w = activity.resources.displayMetrics.widthPixels; val h = activity.resources.displayMetrics.heightPixels
                view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
                view.layout(0, 0, w, h)
                repeat(3) { org.robolectric.shadows.ShadowLooper.idleMainLooper() }
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bmp))
                File(dir, "gp-page-${page + 1}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (e: Throwable) {
                File(dir, "gp-page-${page + 1}-error.txt").writeText(e.toString() + "\n" + e.stackTrace.take(20).joinToString("\n"))
            }
        }
    }
}
