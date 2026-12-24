package uk.matty77o.leanline.ui

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import uk.matty77o.leanline.engine.SeizureEvent
import uk.matty77o.leanline.ui.screens.SeizureDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class SeizureLogTest {
    @Test fun savedCorrectedAndDeleted() {
        val ctx = RuntimeEnvironment.getApplication()
        val now = System.currentTimeMillis()
        uk.matty77o.leanline.engine.FeastDays.chosen = emptySet()   // feast days pause things too; keep this test date-proof
        // An entry saved before lengths existed still loads.
        ctx.getSharedPreferences("seizure_safety", 0).edit().putString("events", "[{\"recordedAtMs\":1000,\"notes\":\"\"}]").commit()
        assertEquals(listOf(SeizureEvent(1000)), SeizureSafetyPrefs.load(ctx))
        val first = SeizureSafetyPrefs.record(ctx, SeizureEvent(now, "Example")).last()
        // Correcting it replaces the entry and keeps the pause where it was.
        val fixed = SeizureSafetyPrefs.record(ctx, first.copy(durationSec = 95, convulsive = false), first)
        assertEquals(2, fixed.size)
        assertEquals(first.copy(durationSec = 95, convulsive = false), fixed.last())
        assertEquals(fixed, SeizureSafetyPrefs.load(ctx))
        assertTrue(SeizureSafetyPrefs.isRestricted(ctx, now))
        SeizureSafetyPrefs.remove(ctx, fixed.last())
        assertFalse(SeizureSafetyPrefs.isRestricted(ctx, now))
        uk.matty77o.leanline.engine.FeastDays.chosen = null
    }

    /** Pictures of the dialog for checking the layout, with fictional data. They go in ui-tour.zip. */
    private fun shot(name: String, fontScale: Float, old: SeizureEvent?, timing: Boolean = false) {
        val app = RuntimeEnvironment.getApplication()
        RuntimeEnvironment.setFontScale(fontScale)
        runBlocking { LeanDb.get(app).dao().saveProfile(ProfileEntity(sex = "MALE", birthYear = 1990, heightCm = 178.0, startWeightKg = 80.0,
            startEpochDay = Dates.today(), targetWeightKg = 75.0, activity = "MIXED", typicalSteps = 6000, usesInsulin = true)) }
        SeizureSafetyPrefs.setTimerStart(app, if (timing) System.currentTimeMillis() - 310_000L else 0L)
        val vm = AppViewModel(app)
        for (i in 0 until 100) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); if (vm.profile.value != null) break; Thread.sleep(50) }
        val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        val view = androidx.compose.ui.platform.ComposeView(activity)
        activity.setContentView(view)
        view.setContent { LeanTheme { CompositionLocalProvider(LocalNav provides Nav(), LocalReducedMotion provides true) { SeizureDialog(vm, old) {} } } }
        repeat(4) { org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val decor = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val w = activity.resources.displayMetrics.widthPixels; val h = activity.resources.displayMetrics.heightPixels
        decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.AT_MOST))
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bmp))
        val dir = File("build/lemy-preview").apply { mkdirs() }
        File(dir, "tour-seizure-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val example get() = SeizureEvent(System.currentTimeMillis() - 3_600_000L, "", 120, true)
    @Test @Config(qualifiers = "w411dp-h1200dp-xhdpi") fun newEntry() = shot("new", 1f, null)
    @Test @Config(qualifiers = "w411dp-h1200dp-xhdpi") fun details() = shot("details", 1f, example)
    @Test @Config(qualifiers = "w360dp-h1300dp-xhdpi") fun narrow() = shot("narrow", 1.3f, example)
    @Test @Config(qualifiers = "w360dp-h900dp-xhdpi") fun timing() = shot("timing", 1.3f, null, timing = true)
}
