package uk.matty77o.leanline.lock

import androidx.compose.ui.graphics.asImageBitmap

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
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

    // The new Lemy: moods, wardrobe, fur and colourways, on a light background.
    @Composable private fun Sheet(cells: List<@Composable () -> Unit>) = Column(Modifier.fillMaxSize().background(Color(0xFFF4F1FA)).padding(8.dp)) {
        cells.chunked(3).forEach { row -> Row { row.forEach { Box(Modifier.weight(1f).height(150.dp), contentAlignment = Alignment.Center) { it() } } } }
    }
    @Test fun lemyMoods() = shot("lemy-sheet-1-moods") {
        Sheet(uk.matty77o.leanline.lemy.Mood.entries.map { m -> @Composable { uk.matty77o.leanline.ui.LemyIcon(140.dp, mood = m, headOnly = false,
            item = uk.matty77o.leanline.lemy.LemyItem.PLAIN, look = uk.matty77o.leanline.lemy.LemyLook()) } })
    }
    @Test fun lemyWear() = shot("lemy-sheet-2-wear") {
        val o = listOf("SANTA", "CROWN", "WIZARD", "PIRATE", "VIKING", "HEADPHONES", "COWBOY", "FLOWER_CROWN", "BUNNY", "CRESCENT", "LANTERN", "GRAD")
        Sheet(o.map { n -> @Composable { uk.matty77o.leanline.ui.LemyIcon(140.dp, headOnly = false,
            item = uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.valueOf(n)), look = uk.matty77o.leanline.lemy.LemyLook()) } })
    }
    @Test fun lemyLooks() = shot("lemy-sheet-3-looks") {
        val looks = uk.matty77o.leanline.lemy.LemyFur.entries.zip(uk.matty77o.leanline.lemy.LemyEyes.entries + uk.matty77o.leanline.lemy.LemyEyes.AMBER)
        val items = listOf(uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.TOP_HAT, 5, uk.matty77o.leanline.lemy.Finish.GLOW),
            uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.CAP, 8), uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.TIARA, 13, uk.matty77o.leanline.lemy.Finish.SPARKLE),
            uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.BOBBLE, 11), uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.HEARTS, 12),
            uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.CROWN, 9, uk.matty77o.leanline.lemy.Finish.RAINBOW))
        Sheet(looks.mapIndexed { i, (f, e) -> @Composable { uk.matty77o.leanline.ui.LemyIcon(140.dp, headOnly = false, mood = uk.matty77o.leanline.lemy.Mood.HAPPY,
            item = items[i], look = uk.matty77o.leanline.lemy.LemyLook(f, e)) } } +
            listOf(@Composable { uk.matty77o.leanline.ui.LemyIcon(110.dp) }, @Composable { uk.matty77o.leanline.ui.LemyIcon(60.dp) }, @Composable { uk.matty77o.leanline.ui.LemyIcon(32.dp) }))
    }

    private val box = uk.matty77o.leanline.ui.AppViewModel.Reveal(drops = listOf(
        uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.WIZARD, 9, uk.matty77o.leanline.lemy.Finish.SPARKLE) to "For logging today",
        uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.DINO) to "For your workout",
        uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.CROWN, 13, uk.matty77o.leanline.lemy.Finish.GLOW) to "For your streak"))
    @Test fun toyBoxMid() = shot("toybox-1-mid") { uk.matty77o.leanline.ui.screens.ToyBoxContent(box, 0.55f) }
    @Test fun toyBoxEnd() = shot("toybox-2-end") { uk.matty77o.leanline.ui.screens.ToyBoxContent(box, 1f) }
    @Test fun lemyOutfits() = shot("lemy-sheet-4-outfits") {
        val o = listOf("HOODIE", "FOOTY", "KILT", "SUPERHERO", "ASTRONAUT", "DINO", "TUXEDO", "TUTU", "ROYAL_ROBE", "PYJAMAS", "KARATE", "SCRUBS")
        Sheet(o.map { n -> @Composable { uk.matty77o.leanline.ui.LemyIcon(140.dp, headOnly = false, item = uk.matty77o.leanline.lemy.LemyItem.PLAIN,
            bodyItem = uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.valueOf(n)), neckItem = uk.matty77o.leanline.lemy.LemyItem.PLAIN,
            look = uk.matty77o.leanline.lemy.LemyLook()) } })
    }

    /** The "Show off my Lemy" GIF: written to the previews so it's on the release page. */
    @Test fun showOffGif() {
        val dir = File("build/lemy-preview").apply { mkdirs() }
        val look = uk.matty77o.leanline.lemy.LemyLook(uk.matty77o.leanline.lemy.LemyFur.CLASSIC, uk.matty77o.leanline.lemy.LemyEyes.AMBER,
            uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.WIZARD, 9, uk.matty77o.leanline.lemy.Finish.SPARKLE), true,
            uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.HOODIE), uk.matty77o.leanline.lemy.LemyItem.PLAIN, "Biscuit")
        val bytes = uk.matty77o.leanline.lemy.LemyGif.render(look, look.wear)
        File(dir, "lemy-showoff.gif").writeBytes(bytes)
        org.junit.Assert.assertTrue(bytes.size > 1000 && String(bytes, 0, 6) == "GIF89a")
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

    // Mix and match: face, paw, back and feet, plus a full combo
    @Test fun lemyMix() = shot("lemy-sheet-5-mix") {
        val L = uk.matty77o.leanline.lemy.LemyLook()
        fun it_(n: String, c: Int = 0, f: uk.matty77o.leanline.lemy.Finish = uk.matty77o.leanline.lemy.Finish.PLAIN) = uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.valueOf(n), c, f)
        val looks = listOf(
            L.with(it_("HEART_GLASSES")).with(it_("BALLOON")), L.with(it_("ANGEL_WINGS")).with(it_("WAND")),
            L.with(it_("DRAGON_WINGS", 0, uk.matty77o.leanline.lemy.Finish.GLOW)).with(it_("VIKING")), L.with(it_("JETPACK")).with(it_("STAR_GLASSES")).with(it_("TRAINERS")),
            L.with(it_("ROLLER_SKATES")).with(it_("HEADPHONES")).with(it_("GUITAR")), L.with(it_("FAIRY_WINGS", 0, uk.matty77o.leanline.lemy.Finish.SPARKLE)).with(it_("BOUQUET")).with(it_("FLOWER_CROWN")),
            L.with(it_("HERO_MASK")).with(it_("SUPERHERO")).with(it_("DUMBBELL")), L.with(it_("SNORKEL")).with(it_("FLIPPERS")),
            L.with(it_("MONOCLE")).with(it_("TOP_HAT")).with(it_("TUXEDO")), L.with(it_("COWBOY_BOOTS")).with(it_("COWBOY")).with(it_("SALTIRE_FLAG")),
            L.with(it_("BAT_WINGS")).with(it_("UMBRELLA")).with(it_("WELLIES")), L.with(it_("BACKPACK")).with(it_("TROPHY", 0, uk.matty77o.leanline.lemy.Finish.GLOW)).with(it_("SLIPPERS")).with(it_("RACKET")))
        Sheet(looks.map { l -> @Composable { uk.matty77o.leanline.ui.LemyIcon(140.dp, headOnly = false, mood = uk.matty77o.leanline.lemy.Mood.HAPPY, item = l.wear, look = l, bodyItem = l.body, neckItem = l.neck) } })
    }
    @Test fun lemyItemIcons() = shot("lemy-sheet-6-items") {
        val n = listOf("MONOCLE", "SNORKEL", "BASKETBALL", "TROPHY", "JETPACK", "BAT_WINGS", "FLIPPERS", "WELLIES", "GUITAR", "SALTIRE_FLAG", "HERO_MASK", "BACKPACK")
        Sheet(n.map { x -> @Composable { uk.matty77o.leanline.ui.LemyItemIcon(uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.valueOf(x)), 130.dp) } })
    }

    // Lemy's corner: every photo booth backdrop, plus the level and scrapbook cards
    @Test fun lemyBooth() = shot("lemy-sheet-7-booth") {
        val l = uk.matty77o.leanline.lemy.LemyLook().with(uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.HEADPHONES))
            .with(uk.matty77o.leanline.lemy.LemyItem(uk.matty77o.leanline.lemy.LemyOutfit.BALLOON))
        Sheet(uk.matty77o.leanline.lemy.Backdrop.entries.map { b -> @Composable {
            androidx.compose.foundation.Image(uk.matty77o.leanline.lemy.PhotoBooth.render(l, b, uk.matty77o.leanline.lemy.Mood.HAPPY, 12).asImageBitmap(), null,
                Modifier.padding(4.dp).fillMaxSize()) } })
    }
    @Test fun lemyCornerCards() = shot("lemy-corner-cards") {
        val st = uk.matty77o.leanline.lemy.LemyStats(daysLogged = 40, longestStreak = 12, bestSteps = 14_000, totalSteps = 260_000, workouts = 11, waterDays = 14, rewards = 1)
        Column(Modifier.fillMaxSize().background(Color(0xFFF4F1FA)).padding(8.dp)) {
            uk.matty77o.leanline.ui.screens.LemyFriendCard(st)
            uk.matty77o.leanline.ui.screens.LemyScrapbookCard(st)
        }
    }
}
