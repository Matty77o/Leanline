package uk.matty77o.leanline.lemy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lemy's corner: friendship level, photo booth and scrapbook. All of it is earned by healthy habits
 * (logging, steps, water, workouts, streaks). Weight lost is never counted here, on purpose.
 */
object LemyLevel {
    const val MAX = 50

    fun xp(s: LemyStats): Long = s.daysLogged * 10L + s.workouts * 15L + s.waterDays * 5L + s.totalSteps / 1000 +
        s.longestStreak * 20L + s.rewards * 100L

    /** Level 2 after about 4 good days; level 10 takes a few months; 50 is a long road. */
    fun level(xp: Long): Int = (1 + sqrt(xp / 40.0).toInt()).coerceIn(1, MAX)
    fun xpFor(level: Int): Long = 40L * (level - 1) * (level - 1)

    private val TITLES = listOf(1 to "New pals", 3 to "Getting to know you", 5 to "Buddies", 8 to "Good mates", 12 to "Best mates",
        17 to "Partners in crime", 23 to "Inseparable", 30 to "Legends together", 40 to "Soulmates (the leopard kind)", 50 to "Max level")
    fun title(level: Int): String = TITLES.last { level >= it.first }.second
}

/** Photo booth backdrops. Each unlocks at a friendship level. */
enum class Backdrop(val label: String, val level: Int) {
    CAVE("Cave", 1), PARK("Park", 2), BEACH("Beach", 4), GYM("Gym", 6), KITCHEN("Kitchen", 8), SNOW("Snowy night", 10),
    PARTY("Party", 13), CITY("City at dusk", 16), HIGHLANDS("Highlands", 20), SPACE("Space", 25);

    fun open(level: Int) = level >= this.level
}

object PhotoBooth {
    const val SIZE = 1080
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun grad(c: Canvas, top: Int, bottom: Int, y0: Float = 0f, y1: Float = SIZE.toFloat()) {
        f.shader = LinearGradient(0f, y0, 0f, y1, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, y0, SIZE.toFloat(), y1, f); f.shader = null
    }
    private fun hills(c: Canvas, y: Float, amp: Float, col: Int, phase: Float = 0f) {
        val p = Path().apply {
            moveTo(0f, SIZE.toFloat()); lineTo(0f, y)
            var x = 0f
            while (x <= SIZE) { lineTo(x, y - amp * sin(x / SIZE * 2.4f * PI.toFloat() + phase)); x += 20f }
            lineTo(SIZE.toFloat(), SIZE.toFloat()); close()
        }
        f.color = col; c.drawPath(p, f)
    }
    private fun stars(c: Canvas, n: Int, maxY: Float, seed: Int) {
        val r = java.util.Random(seed.toLong())
        repeat(n) { f.color = Color.argb(120 + r.nextInt(135), 255, 255, 255); c.drawCircle(r.nextFloat() * SIZE, r.nextFloat() * maxY, 2f + r.nextFloat() * 4f, f) }
    }

    fun drawBackdrop(c: Canvas, b: Backdrop) {
        val S = SIZE.toFloat()
        when (b) {
            Backdrop.CAVE -> {
                grad(c, Color.rgb(74, 52, 38), Color.rgb(40, 27, 20))
                f.color = Color.rgb(28, 18, 13); c.drawOval(RectF(140f, 260f, 940f, 1180f), f)
                f.shader = RadialGradient(540f, 700f, 420f, Color.argb(90, 255, 190, 110), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawCircle(540f, 700f, 420f, f); f.shader = null
                f.color = Color.rgb(92, 66, 48)
                for ((x, y, r) in listOf(Triple(90f, 980f, 110f), Triple(990f, 1000f, 130f), Triple(260f, 1050f, 70f))) c.drawCircle(x, y, r, f)
                f.color = Color.rgb(120, 92, 70); c.drawRect(0f, 930f, S, S, f)
            }
            Backdrop.PARK -> {
                grad(c, Color.rgb(140, 206, 255), Color.rgb(214, 238, 255), 0f, 760f)
                f.color = Color.rgb(255, 214, 90); c.drawCircle(860f, 180f, 90f, f)
                f.color = Color.WHITE; for ((x, y) in listOf(220f to 170f, 300f to 150f, 380f to 175f)) c.drawCircle(x, y, 60f, f)
                hills(c, 720f, 60f, Color.rgb(126, 196, 96)); hills(c, 820f, 40f, Color.rgb(98, 172, 76), 1.4f)
                for (x in listOf(120f, 960f)) { f.color = Color.rgb(120, 80, 50); c.drawRect(x - 14f, 600f, x + 14f, 790f, f)
                    f.color = Color.rgb(70, 150, 70); c.drawCircle(x, 560f, 110f, f) }
            }
            Backdrop.BEACH -> {
                grad(c, Color.rgb(120, 200, 255), Color.rgb(255, 222, 190), 0f, 620f)
                f.color = Color.rgb(255, 196, 80); c.drawCircle(540f, 560f, 120f, f)
                grad(c, Color.rgb(40, 150, 210), Color.rgb(90, 200, 230), 600f, 840f)
                f.color = Color.argb(150, 255, 255, 255); for (i in 0 until 6) c.drawRoundRect(RectF(60f + i * 170f, 680f + (i % 2) * 60f, 180f + i * 170f, 692f + (i % 2) * 60f), 6f, 6f, f)
                f.color = Color.rgb(244, 214, 160); c.drawRect(0f, 820f, S, S, f)
                f.color = Color.rgb(255, 92, 138); c.drawCircle(150f, 960f, 40f, f)
            }
            Backdrop.GYM -> {
                grad(c, Color.rgb(64, 72, 96), Color.rgb(40, 46, 64))
                f.color = Color.rgb(170, 120, 80); c.drawRect(0f, 860f, S, S, f)
                f.color = Color.rgb(140, 98, 64); for (i in 0..10) c.drawRect(i * 110f, 860f, i * 110f + 4f, S, f)
                f.color = Color.rgb(30, 32, 44); c.drawRect(60f, 420f, 300f, 440f, f); c.drawRect(780f, 420f, 1020f, 440f, f)
                for (x in listOf(80f, 140f, 200f, 260f, 800f, 860f, 920f, 980f)) { f.color = Color.rgb(230, 70, 80); c.drawRoundRect(RectF(x - 18f, 380f, x + 18f, 420f), 8f, 8f, f) }
                f.color = Color.argb(60, 255, 255, 255); c.drawRect(380f, 120f, 700f, 300f, f)
            }
            Backdrop.KITCHEN -> {
                grad(c, Color.rgb(250, 246, 236), Color.rgb(236, 228, 212))
                f.color = Color.rgb(214, 236, 230); for (r in 0 until 8) for (k in 0 until 10) if ((r + k) % 2 == 0) c.drawRect(k * 108f, 300f + r * 60f, k * 108f + 108f, 360f + r * 60f, f)
                f.color = Color.rgb(180, 140, 100); c.drawRect(0f, 840f, S, S, f)
                f.color = Color.rgb(150, 112, 78); c.drawRect(0f, 840f, S, 870f, f)
                for ((x, col) in listOf(840f to Color.rgb(240, 70, 60), 900f to Color.rgb(250, 190, 50), 960f to Color.rgb(90, 180, 70))) { f.color = col; c.drawCircle(x, 800f, 34f, f) }
            }
            Backdrop.SNOW -> {
                grad(c, Color.rgb(24, 36, 78), Color.rgb(70, 90, 150)); stars(c, 90, 700f, 7)
                f.color = Color.rgb(250, 250, 220); c.drawCircle(200f, 200f, 70f, f)
                for (x in listOf(90f, 300f, 820f, 1000f)) { f.color = Color.rgb(30, 90, 70)
                    c.drawPath(Path().apply { moveTo(x, 560f); lineTo(x - 90f, 860f); lineTo(x + 90f, 860f); close() }, f) }
                hills(c, 840f, 30f, Color.rgb(240, 246, 255))
                stars(c, 60, S, 99)
            }
            Backdrop.PARTY -> {
                grad(c, Color.rgb(120, 60, 200), Color.rgb(230, 90, 170))
                val cols = intArrayOf(Color.rgb(255, 211, 77), Color.rgb(77, 182, 255), Color.rgb(255, 255, 255), Color.rgb(120, 230, 140))
                for (i in 0 until 12) { f.color = cols[i % 4]
                    c.drawPath(Path().apply { moveTo(i * 90f, 90f + (i % 2) * 10f); lineTo(i * 90f + 90f, 90f + ((i + 1) % 2) * 10f); lineTo(i * 90f + 45f, 190f); close() }, f) }
                val r = java.util.Random(3)
                repeat(80) { f.color = cols[r.nextInt(4)]; val x = r.nextFloat() * S; val y = 220f + r.nextFloat() * 800f
                    c.save(); c.rotate(r.nextFloat() * 90f, x, y); c.drawRect(x, y, x + 16f, y + 8f, f); c.restore() }
                f.color = Color.argb(60, 0, 0, 0); c.drawRect(0f, 900f, S, S, f)
            }
            Backdrop.CITY -> {
                grad(c, Color.rgb(255, 150, 110), Color.rgb(120, 80, 160))
                val r = java.util.Random(11); var x = 0f
                while (x < S) { val w = 90f + r.nextFloat() * 90f; val h = 260f + r.nextFloat() * 360f
                    f.color = Color.rgb(50, 40, 80); c.drawRect(x, 900f - h, x + w - 8f, 900f, f)
                    f.color = Color.rgb(255, 220, 120); var y = 920f - h
                    while (y < 880f) { var wx = x + 14f; while (wx < x + w - 30f) { if (r.nextInt(3) > 0) c.drawRect(wx, y, wx + 14f, y + 18f, f); wx += 28f }; y += 40f }
                    x += w }
                f.color = Color.rgb(40, 34, 60); c.drawRect(0f, 900f, S, S, f)
            }
            Backdrop.HIGHLANDS -> {
                grad(c, Color.rgb(170, 200, 230), Color.rgb(230, 236, 240), 0f, 700f)
                hills(c, 560f, 120f, Color.rgb(110, 120, 150)); hills(c, 660f, 80f, Color.rgb(110, 140, 100), 2f)
                grad(c, Color.rgb(90, 130, 170), Color.rgb(140, 170, 200), 700f, 820f)
                f.color = Color.rgb(140, 160, 90); c.drawRect(0f, 820f, S, S, f)
                val r = java.util.Random(5); repeat(120) { f.color = Color.rgb(160 + r.nextInt(40), 80, 170); c.drawCircle(r.nextFloat() * S, 840f + r.nextFloat() * 240f, 6f + r.nextFloat() * 6f, f) }
            }
            Backdrop.SPACE -> {
                grad(c, Color.rgb(16, 10, 40), Color.rgb(50, 20, 90)); stars(c, 160, S, 42)
                f.color = Color.rgb(255, 150, 90); c.drawCircle(860f, 240f, 110f, f)
                f.style = Paint.Style.STROKE; f.strokeWidth = 14f; f.color = Color.rgb(255, 220, 160)
                c.drawOval(RectF(700f, 210f, 1020f, 270f), f); f.style = Paint.Style.FILL
                f.color = Color.rgb(200, 200, 220); c.drawOval(RectF(-200f, 860f, 1280f, 1400f), f)
                f.color = Color.rgb(170, 170, 195); for ((x, y, r) in listOf(Triple(200f, 960f, 40f), Triple(820f, 1000f, 60f), Triple(520f, 1040f, 30f))) c.drawCircle(x, y, r, f)
            }
        }
    }

    /** A square photo of Lemy in the full look, on a backdrop, with a little name card. */
    fun render(look: LemyLook, b: Backdrop, mood: Mood, level: Int): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawBackdrop(c, b)
        // Soft shadow, then Lemy (art is 100×100)
        f.color = Color.argb(70, 0, 0, 0); c.drawOval(RectF(330f, 960f, 750f, 1010f), f)
        c.save(); c.translate(180f, 290f); c.scale(7.2f, 7.2f)
        LemyArt.draw(c, LemyArt.Pose(mood = mood, item = look.wear, bodyItem = look.body, neckItem = look.neck, look = look,
            faceItem = look.face, backItem = look.back, handItem = look.hand, feetItem = look.feet, time = 1.2f))
        c.restore()
        // Name card
        val text = "${look.name}  ·  Level $level"
        f.textSize = 44f; f.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val w = f.measureText(text)
        f.color = Color.argb(215, 255, 255, 255); c.drawRoundRect(RectF(540 - w / 2 - 34, 40f, 540 + w / 2 + 34, 124f), 42f, 42f, f)
        f.color = Color.rgb(60, 40, 30); f.textAlign = Paint.Align.CENTER; c.drawText(text, 540f, 98f, f)
        f.textSize = 28f; f.typeface = Typeface.DEFAULT; f.color = Color.argb(200, 255, 255, 255)
        c.drawText("Made with Leanline", 540f, SIZE - 24f, f); f.textAlign = Paint.Align.LEFT
        return bmp
    }
}

/** Lemy's scrapbook: a page for each habit milestone you reach together. */
object LemyScrapbook {
    data class Page(val emoji: String, val title: String, val how: String, val test: (LemyStats) -> Boolean, val caption: () -> String)

    private val N get() = LemyName.value
    val PAGES: List<Page> = listOf(
        Page("📖", "Day one", "Log your first day", { it.daysLogged >= 1 }) { "The day we met. You logged your first day and I came out of my cave. Best day ever." },
        Page("📅", "A week together", "Log 7 days", { it.daysLogged >= 7 }) { "Seven days logged. I've started saving you the comfy rock." },
        Page("🔥", "On a roll", "Log 7 days in a row", { it.longestStreak >= 7 }) { "A whole week in a row. $N did a little victory lap." },
        Page("🚶", "Big walk", "Walk 10,000 steps in a day", { it.bestSteps >= 10_000 }) { "Ten thousand steps in one day! My paws are tired just thinking about it." },
        Page("💧", "Hydrated", "Drink 1.5 litres on 10 days", { it.waterDays >= 10 }) { "Ten well-watered days. You're basically a houseplant now. A thriving one." },
        Page("💪", "First workout", "Log a workout", { it.workouts >= 1 }) { "Your first workout. I flexed too. Nobody noticed. Fine." },
        Page("🗓️", "A month of us", "Log 30 days", { it.daysLogged >= 30 }) { "Thirty days logged. That's a habit, that is." },
        Page("🎁", "First reward", "Earn a reward", { it.rewards >= 1 }) { "We earned a reward! I may have opened it with my teeth." },
        Page("🏃", "Ten workouts", "Log 10 workouts", { it.workouts >= 10 }) { "Ten workouts in the bag. $N's started doing press-ups in the cave." },
        Page("🌍", "100,000 steps", "Walk 100,000 steps in total", { it.totalSteps >= 100_000 }) { "A hundred thousand steps together. That's a proper adventure." },
        Page("⭐", "Thirty in a row", "Log 30 days in a row", { it.longestStreak >= 30 }) { "Thirty days in a row. I made you a crown out of leaves." },
        Page("🥾", "Monster walk", "Walk 20,000 steps in a day", { it.bestSteps >= 20_000 }) { "Twenty thousand steps! Did we walk to Stonehaven?" },
        Page("🌊", "Water champ", "Drink 1.5 litres on 50 days", { it.waterDays >= 50 }) { "Fifty hydrated days. I'm putting this one on the fridge." },
        Page("🏋️", "Fifty workouts", "Log 50 workouts", { it.workouts >= 50 }) { "Fifty workouts. You're stronger than you were. I can tell." },
        Page("💯", "Hundred days", "Log 100 days", { it.daysLogged >= 100 }) { "A hundred days logged. I've run out of stickers for this page." },
        Page("🏔️", "A million steps", "Walk 1,000,000 steps in total", { it.totalSteps >= 1_000_000 }) { "One million steps. That's like walking from Aberdeen to London and a bit." },
        Page("👑", "Hundred in a row", "Log 100 days in a row", { it.longestStreak >= 100 }) { "A hundred days in a row. Legend. Absolute legend." },
        Page("🎂", "A year of us", "Log 365 days", { it.daysLogged >= 365 }) { "A whole year together. Happy anniversary. I got you a stick." })
}
