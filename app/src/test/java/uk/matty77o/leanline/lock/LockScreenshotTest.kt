package uk.matty77o.leanline.lock

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.ui.LeanTheme
import java.io.File

/** Screenshots of Lemy's exercise lock in each state (saved to build/lemy-preview, attached to each release). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class LockScreenshotTest {

    /** Stand-in for the live front camera: a person mid jumping jack. */
    @Composable
    private fun FakeCamera() {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A4A5A), Color(0xFF1E252C)))), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize().padding(top = 20.dp, bottom = 90.dp)) {
                val cx = size.width / 2; val top = 30f; val s = size.height / 600f
                val c = Color(0xFFFFE0B2); val w = 18f * s
                drawCircle(c, 40f * s, Offset(cx, top + 40f * s))
                drawLine(c, Offset(cx, top + 85f * s), Offset(cx, top + 300f * s), w, StrokeCap.Round)
                drawLine(c, Offset(cx, top + 120f * s), Offset(cx - 150f * s, top + 10f * s), w, StrokeCap.Round)
                drawLine(c, Offset(cx, top + 120f * s), Offset(cx + 150f * s, top + 10f * s), w, StrokeCap.Round)
                drawLine(c, Offset(cx, top + 300f * s), Offset(cx - 130f * s, top + 520f * s), w, StrokeCap.Round)
                drawLine(c, Offset(cx, top + 300f * s), Offset(cx + 130f * s, top + 520f * s), w, StrokeCap.Round)
            }
            Text("Front camera (live, nothing recorded)", color = Color(0x99FFFFFF), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        val dir = File("build/lemy-preview").apply { mkdirs() }
        try {
            val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
            val view = androidx.compose.ui.platform.ComposeView(activity)
            activity.setContentView(view)
            view.setContent { LeanTheme { content() } }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val w = activity.resources.displayMetrics.widthPixels; val h = activity.resources.displayMetrics.heightPixels
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Throwable) {
            // Write the problem into an image so it shows up with the release.
            runCatching {
                val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp); c.drawColor(android.graphics.Color.WHITE)
                val p = android.graphics.Paint().apply { textSize = 22f; color = android.graphics.Color.BLACK }
                (e.toString() + "\n" + e.stackTrace.take(25).joinToString("\n")).lines().forEachIndexed { i, l -> c.drawText(l.take(110), 10f, 30f + i * 28f, p) }
                File(dir, "$name-error.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            Assume.assumeNoException("Screens can't be drawn here", e)
        }
    }

    private val none: () -> Unit = {}

    // Rewards: the reveal at different moments (box, burst, card), for a reward and a forfeit.
    private val treat = uk.matty77o.leanline.ui.AppViewModel.Reveal(uk.matty77o.leanline.engine.Rewards.Kind.TREAT, count = 1)
    private val forfeit = uk.matty77o.leanline.ui.AppViewModel.Reveal(forfeit = uk.matty77o.leanline.data.RewardsPrefs.Forfeit(20000, "Over by 420 kcal yesterday",
        uk.matty77o.leanline.engine.Rewards.Task.WALK_5K, uk.matty77o.leanline.engine.Rewards.Penalty.KCAL_TWO_DAYS, uk.matty77o.leanline.engine.Rewards.Status.PENDING))
    private val passes = mapOf(uk.matty77o.leanline.engine.Rewards.Kind.PASS to 1)
    @Test fun revealBox() = shot("reveal-1-box") { uk.matty77o.leanline.ui.screens.RevealContent(treat, 0f, false, emptyMap()) }
    @Test fun revealBurst() = shot("reveal-2-burst") { uk.matty77o.leanline.ui.screens.RevealContent(treat, 0.3f, true, emptyMap()) }
    @Test fun revealReward() = shot("reveal-3-reward") { uk.matty77o.leanline.ui.screens.RevealContent(treat, 1f, true, emptyMap()) }
    @Test fun revealForfeitBurst() = shot("reveal-4-forfeit-burst") { uk.matty77o.leanline.ui.screens.RevealContent(forfeit, 0.45f, true, passes) }
    @Test fun revealForfeit() = shot("reveal-5-forfeit") { uk.matty77o.leanline.ui.screens.RevealContent(forfeit, 1f, true, passes) }

    // Lemy's tour over a stand-in screen, with the spotlight on a tab.
    @Composable private fun FakeApp() = Box(Modifier.fillMaxSize().background(Color(0xFFF3F1F8)))
    private fun tour(step: Int) {
        uk.matty77o.leanline.ui.Tour.targets["tab_DIARY"] = androidx.compose.ui.geometry.Rect(250f, 2420f, 400f, 2564f)
        uk.matty77o.leanline.ui.Tour.targets["plus"] = androidx.compose.ui.geometry.Rect(1020f, 2412f, 1212f, 2572f)
        shot("lemytour-$step") { Box { FakeApp(); uk.matty77o.leanline.ui.TourOverlay(step, none, none, none) } }
    }
    @Test fun tourWelcome() = tour(0)
    @Test fun tourPlus() = tour(2)
    @Test fun tourDiary() = tour(3)

    @Test fun feastLockout() = shot("feast-lockout") {
        uk.matty77o.leanline.ui.screens.FeastLockout(uk.matty77o.leanline.engine.FeastDays.Feast("Boxing Day", "🎁", 0, "boxing"),
            java.time.LocalDate.of(2030, 12, 27).atStartOfDay(uk.matty77o.leanline.data.Dates.zone).toInstant().toEpochMilli()) {}
    }

    @Test fun locked() = shot("lock-1-locked") {
        LockContent(Move.JUMPING_JACKS, 24, 19, null, null, { FakeCamera() }, false, "", null, none, {}, none, none, none, next = "Now back together", step = "Move 1 of 3 · then 16 lunges", stillDemo = true)
    }

    @Test fun cantSeeYou() = shot("lock-2-step-back") {
        LockContent(Move.SKY_PUNCHES, 40, 7, "Step back so I can see your legs, feet included.", null, { FakeCamera() }, false, "", null, none, {}, none, none, none, stillDemo = true)
    }

    @Test fun emergencyCode() = shot("lock-3-emergency-code") {
        LockContent(Move.BURPEES, 16, 3, null, null, { FakeCamera() }, true, "2718", null, none, {}, none, none, none, stillDemo = true)
    }

    @Test fun done() = shot("lock-4-phone-back") {
        LockContent(Move.HIGH_KNEES, 100, 100, null, 11.0, { FakeCamera() }, false, "", null, none, {}, none, none, none, stillDemo = true)
    }
}
