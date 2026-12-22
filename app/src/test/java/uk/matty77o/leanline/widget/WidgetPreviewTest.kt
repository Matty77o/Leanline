package uk.matty77o.leanline.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.R
import java.io.File

/** Draws the home-screen widget at each size with made-up numbers, for checking how it looks (attached to releases). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetPreviewTest {
    private val s = WidgetMetrics.State(eaten = 1100.0, target = 2200.0, protein = 48.0, proteinTarget = 120.0, waterMl = 800, waterTarget = 2000, steps = 2734, minute = 17 * 60)

    private fun render(layout: Int, wDp: Int, hDp: Int, name: String, night: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val d = ctx.resources.displayMetrics.density
        val v = LayoutInflater.from(ctx).inflate(layout, null)
        v.findViewById<ImageView>(R.id.widget_ring).setImageBitmap(LeanlineWidgetProvider.ringBitmap(s, night))
        val (big, label) = WidgetMetrics.ringText(s)
        v.findViewById<TextView>(R.id.widget_left).text = big
        v.findViewById<TextView>(R.id.widget_left_label).text = label
        v.findViewById<TextView?>(R.id.widget_say)?.text = WidgetMetrics.line(s)
        val large = layout == R.layout.leanline_widget_large
        listOf(Triple(R.id.widget_protein_value, R.id.widget_protein_bar, R.id.widget_protein_label),
            Triple(R.id.widget_water_value, R.id.widget_water_bar, R.id.widget_water_label),
            Triple(R.id.widget_steps_value, R.id.widget_steps_bar, R.id.widget_steps_label)).zip(WidgetMetrics.statItems(s)).forEach { (ids, st) ->
            v.findViewById<TextView?>(ids.first)?.text = if (large) st.long else st.short
            v.findViewById<ProgressBar?>(ids.second)?.progress = (st.fraction * 100).toInt()
            if (!large) v.findViewById<TextView?>(ids.third)?.text = st.label
        }
        v.findViewById<TextView?>(R.id.widget_title)?.text = "Good evening, Sam"
        v.findViewById<TextView?>(R.id.widget_date)?.text = "Mon 7 Jan"
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w + 40, h + 40, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(if (night) 0xFF5A4A44.toInt() else 0xFFB9A89E.toInt()); c.translate(20f, 20f); v.draw(c)
        File("build/lemy-preview").apply { mkdirs() }.let { File(it, "widget-$name.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 100, o) } }
    }

    @Test fun light() {
        render(R.layout.leanline_widget, 360, 170, "medium", false)
        render(R.layout.leanline_widget, 340, 185, "medium-phone", false)
        render(R.layout.leanline_widget_large, 360, 290, "large", false)
        render(R.layout.leanline_widget_small, 170, 170, "small", false)
    }

    @Test @Config(qualifiers = "night") fun dark() {
        render(R.layout.leanline_widget, 360, 170, "medium-dark", true)
        render(R.layout.leanline_widget, 340, 185, "medium-phone-dark", true)
        render(R.layout.leanline_widget_large, 360, 290, "large-dark", true)
    }
}
