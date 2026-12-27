package uk.matty77o.leanline.lemy

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser

/**
 * Lemy the leopard cub, drawn in code: a chibi cub with a big head, sparkly eyes, rosettes and a curly tail.
 * Art space is 100 × 100 (feet on y ≈ 96, hats can reach y ≈ −10). Everything that moves is in [Pose], so the same
 * drawing serves the animated view, still icons, the widget and screenshots.
 */
object LemyArt {
    /** Everything that changes from frame to frame. */
    data class Pose(
        val mood: Mood = Mood.HAPPY,
        val item: LemyItem = LemyItem.PLAIN,
        /** Full outfit on his body, and something round his neck. */
        val bodyItem: LemyItem = LemyItem.PLAIN, val neckItem: LemyItem = LemyItem.PLAIN,
        val faceItem: LemyItem = LemyItem.PLAIN, val backItem: LemyItem = LemyItem.PLAIN,
        val handItem: LemyItem = LemyItem.PLAIN, val feetItem: LemyItem = LemyItem.PLAIN,
        /** Trick props: skateboard under him, juggling balls, and so on. */
        val prop: Int = 0, val propT: Float = 0f,
        /** 0 = eyes open, 1 = shut. */
        val blink: Float = 0f,
        /** Where the pupils look, about −1..1 each way. */
        val lookX: Float = 0f, val lookY: Float = 0f,
        /** Mouth open while talking, 0..1. */
        val talk: Float = 0f,
        /** Up is negative. */
        val bounce: Float = 0f,
        /** 1 = normal; above 1 tall and thin, below 1 squashed. */
        val stretch: Float = 1f,
        val headTilt: Float = 0f,
        val tailWag: Float = 0f,
        val earL: Float = 0f, val earR: Float = 0f,
        /** Right paw raised in a wave, 0..1 (and waving with [waveSwing]). */
        val wave: Float = 0f, val waveSwing: Float = 0f,
        /** Both paws up (cheering), 0..1. */
        val cheer: Float = 0f,
        /** Seconds, for little twinkles and floating z's. */
        val time: Float = 0f,
        /** Just the head (for small icons). */
        val headOnly: Boolean = false,
        /** Eyes open even when happy or proud (home-screen icons, so Lemy can look at the ring). */
        val wideEyes: Boolean = false,
        /** Fur and eyes; null = this phone's Lemy. */
        val look: LemyLook? = null
    )

    // Palette (set from the look on each draw)
    private var FUR = LemyFur.CLASSIC.fur
    private var FUR_L = LemyFur.CLASSIC.light
    private var FUR_D = LemyFur.CLASSIC.dark
    private var CREAM = LemyFur.CLASSIC.cream
    private var SPOT = LemyFur.CLASSIC.spot
    private var LINE = LemyFur.CLASSIC.line
    private var EYES = LemyEyes.AMBER
    private val INK = Color.rgb(43, 26, 18)
    private val PINK = Color.rgb(255, 159, 176)
    private val NOSE = Color.rgb(90, 46, 34)
    private val MOUTH = Color.rgb(156, 47, 60)
    private val TONGUE = Color.rgb(255, 128, 149)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true; typeface = android.graphics.Typeface.DEFAULT_BOLD }

    private val headShaders = HashMap<LemyFur, RadialGradient>()
    private val bodyShaders = HashMap<LemyFur, RadialGradient>()
    private var furNow = LemyFur.CLASSIC
    private val headShader get() = headShaders.getOrPut(furNow) {
        RadialGradient(43.6f, 30.3f, 51f, intArrayOf(FUR_L, FUR, FUR_D), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP) }
    private val bodyShader get() = bodyShaders.getOrPut(furNow) {
        RadialGradient(47.8f, 63.2f, 32f, intArrayOf(FUR_L, FUR, FUR_D), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP) }
    private fun usePalette(l: LemyLook) {
        val f = l.fur; furNow = f
        FUR = f.fur; FUR_L = f.light; FUR_D = f.dark; CREAM = f.cream; SPOT = f.spot; LINE = f.line; EYES = l.eyes
    }

    private val cache = HashMap<String, Path>()
    /** SVG path data → Path, parsed once. */
    private fun p(d: String): Path = cache.getOrPut(d) { PathParser.createPathFromPathData(d) }

    private fun fill(c: Canvas, path: Path, color: Int, alpha: Float = 1f) {
        fill.shader = null; fill.color = color; fill.alpha = (alpha * 255).toInt(); c.drawPath(path, fill)
    }
    private fun stroke(c: Canvas, path: Path, color: Int, w: Float, alpha: Float = 1f) {
        line.color = color; line.strokeWidth = w; line.alpha = (alpha * 255).toInt(); c.drawPath(path, line)
    }
    private fun oval(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, alpha: Float = 1f) {
        fill.shader = null; fill.color = color; fill.alpha = (alpha * 255).toInt(); c.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), fill)
    }
    private fun ovalLine(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, w: Float) {
        line.color = color; line.strokeWidth = w; line.alpha = 255; c.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), line)
    }

    private fun rosette(c: Canvas, x: Float, y: Float, s: Float, rot: Float) {
        c.save(); c.translate(x, y); c.rotate(rot); c.scale(s, s)
        line.color = SPOT; line.strokeWidth = 1.5f; line.alpha = 255
        c.drawPath(p("M-3,-1.2 a3.2,2.6 0 0 1 5.5,-1.4"), line)
        c.drawPath(p("M3.3,0.4 a3.2,2.6 0 0 1 -1.6,2.9"), line)
        c.drawPath(p("M-0.8,2.9 a3.2,2.6 0 0 1 -2.7,-2.2"), line)
        oval(c, 0f, 0.2f, 1.6f, 1.2f, FUR_D, 0.55f)
        c.restore()
    }

    /** Draws Lemy in art space (0..100). The caller scales and positions the canvas. */
    fun draw(c: Canvas, pose: Pose) {
        usePalette(pose.look ?: LemyLook.current)
        val m = pose.mood
        if (pose.headOnly) { drawHead(c, pose); return }
        // Ground shadow (doesn't bounce; shrinks as he hops)
        val lift = (-pose.bounce).coerceAtLeast(0f)
        oval(c, 50f, 95f, 24f - lift * 0.5f, 3.2f, Color.BLACK, (0.13f - lift * 0.004f).coerceAtLeast(0.04f))

        c.save()
        c.translate(0f, pose.bounce)
        c.scale(1f / pose.stretch, pose.stretch, 50f, 96f)

        // Tail (behind the body)
        c.save(); c.rotate(pose.tailWag, 70f, 80f)
        val tail = p("M70,80 C86,82 92,70 88,60 C85,52 78,54 80,60")
        stroke(c, tail, LINE, 8.6f); stroke(c, tail, FUR, 6.4f)
        oval(c, 80.4f, 59.4f, 3.3f, 3.3f, SPOT)
        stroke(c, p("M86.5,70 l3,1.5 M88.6,62 l3.2,-0.6"), SPOT, 2f)
        c.restore()
        outfitLayer(c, pose, item = pose.backItem) { LemyOutfits.drawBack(c, pose.backItem.outfit) }
        outfitLayer(c, pose, item = pose.bodyItem) { LemyOutfits.drawBack(c, pose.bodyItem.outfit) }
        if (pose.prop == 1) LemyProps.skateboard(c, pose.propT)

        // Body
        fill.shader = bodyShader; fill.alpha = 255; c.drawOval(RectF(28f, 58f, 72f, 94f), fill); fill.shader = null
        ovalLine(c, 50f, 76f, 22f, 18f, LINE, 1.6f)
        oval(c, 50f, 80f, 13f, 12f, CREAM)
        rosette(c, 34f, 72f, 0.9f, -20f); rosette(c, 66f, 71f, 0.9f, 25f); rosette(c, 37f, 85f, 0.7f, 10f)
        outfitLayer(c, pose, item = pose.bodyItem) { LemyOutfits.drawBody(c, pose.bodyItem.outfit, LINE) }

        // Feet
        for (x in listOf(39f, 61f)) {
            oval(c, x, 92f, 8f, 5f, FUR); ovalLine(c, x, 92f, 8f, 5f, LINE, 1.5f)
            oval(c, x, 93.2f, 5f, 2.8f, CREAM)
            stroke(c, p("M${x - 2.6f},90.4 v1.6 M$x,90 v1.8 M${x + 2.6f},90.4 v1.6"), LINE, 0.9f)
        }
        outfitLayer(c, pose, item = pose.feetItem) { LemyOutfits.drawFeet(c, pose.feetItem.outfit) }
        // Scarf-type outfits sit on the neck, under the head
        outfitLayer(c, pose) { LemyOutfits.drawNeck(c, pose.item.outfit) }
        outfitLayer(c, pose, item = pose.neckItem) { LemyOutfits.drawNeck(c, pose.neckItem.outfit) }

        // Arms: left one (his right) can cheer; right one can wave or cheer
        drawArm(c, 33f, 1f, maxOf(pose.cheer, 0f), 0f)
        drawArm(c, 67f, -1f, maxOf(pose.cheer, pose.wave), if (pose.wave > 0f) pose.waveSwing else 0f) {
            outfitLayer(c, pose, item = pose.handItem) { LemyOutfits.drawHand(c, pose.handItem.outfit) }
        }

        drawHead(c, pose)
        c.restore()
        drawMoodExtras(c, m, pose.time)
        if (pose.prop == 2) LemyProps.juggle(c, pose.propT)
        if (pose.prop == 3) LemyProps.magic(c, pose.propT)
    }

    private inline fun drawArm(c: Canvas, x: Float, side: Float, raise: Float, swing: Float, held: () -> Unit = {}) {
        c.save()
        // Raise around the shoulder
        c.rotate(side * (raise * 150f + swing), x + side * 2f, 71f)
        c.save(); c.rotate(-15f * side, x, 79f)
        oval(c, x, 79f, 6f, 7.5f, FUR); ovalLine(c, x, 79f, 6f, 7.5f, LINE, 1.5f)
        c.restore()
        stroke(c, p("M${x - 2.2f},83.5 v1.4 M${x + 2.2f},83.5 v1.4"), LINE, 0.9f)
        held()
        c.restore()
    }

    private fun drawHead(c: Canvas, pose: Pose) {
        val m = pose.mood
        c.save()
        c.rotate(pose.headTilt, 50f, 62f)
        // Ears
        drawEar(c, 27f, 1f, pose.earL + if (m == Mood.SAD || m == Mood.SLEEPY) -14f else if (m == Mood.SURPRISED) 6f else 0f)
        drawEar(c, 73f, -1f, pose.earR + if (m == Mood.SAD || m == Mood.SLEEPY) 14f else if (m == Mood.SURPRISED) -6f else 0f)
        outfitLayer(c, pose) { LemyOutfits.drawBehindHead(c, pose.item.outfit) }
        // Head
        val head = p("M50,13 C72,13 84,26 84,42 C84,58 70,66 50,66 C30,66 16,58 16,42 C16,26 28,13 50,13 Z")
        fill.shader = headShader; fill.alpha = 255; c.drawPath(head, fill); fill.shader = null
        stroke(c, head, LINE, 1.8f)
        for ((x, y, r) in listOf(Triple(42f, 21f, 1.6f), Triple(50f, 19f, 1.9f), Triple(58f, 21f, 1.6f), Triple(46f, 26f, 1.1f), Triple(54f, 26f, 1.1f),
                Triple(22f, 40f, 1.4f), Triple(20f, 46f, 1.1f), Triple(78f, 40f, 1.4f), Triple(80f, 46f, 1.1f))) oval(c, x, y, r, r, SPOT)
        rosette(c, 28f, 30f, 0.75f, -30f); rosette(c, 72f, 30f, 0.75f, 30f)
        // Muzzle
        fill(c, p("M50,47 C58,47 64,51 64,56 C64,61 58,64 50,64 C42,64 36,61 36,56 C36,51 42,47 50,47 Z"), CREAM)
        // Blush
        val angry = m == Mood.ANGRY
        oval(c, 29f, 52f, if (angry) 6f else 5f, if (angry) 3.6f else 3f, if (angry) Color.rgb(255, 90, 90) else PINK, if (angry) 0.55f else 0.65f)
        oval(c, 71f, 52f, if (angry) 6f else 5f, if (angry) 3.6f else 3f, if (angry) Color.rgb(255, 90, 90) else PINK, if (angry) 0.55f else 0.65f)
        drawEyes(c, pose)
        // Nose
        fill(c, p("M45.5,50.5 C45.5,48.6 54.5,48.6 54.5,50.5 C54.5,52.4 51.6,54.4 50,54.4 C48.4,54.4 45.5,52.4 45.5,50.5 Z"), NOSE)
        oval(c, 48.6f, 50f, 1.5f, 0.8f, Color.WHITE, 0.5f)
        drawMouth(c, pose)
        // Whiskers
        stroke(c, p("M36,55 L26,53.5 M36,57.5 L27,58.5 M64,55 L74,53.5 M64,57.5 L73,58.5"), LINE, 0.8f, 0.6f)
        outfitLayer(c, pose, item = pose.faceItem) { LemyOutfits.drawFace(c, pose.faceItem.outfit) }
        outfitLayer(c, pose, glow = true) { LemyOutfits.drawOnHead(c, pose.item.outfit) }
        if (pose.item.finish == Finish.SPARKLE || pose.item.finish == Finish.RAINBOW) sparkles(c, pose.time)
        c.restore()
    }

    private val layerPaint = Paint()
    /** Draws an outfit part in its colourway (and with a glow for Glowing items). */
    private inline fun outfitLayer(c: Canvas, pose: Pose, glow: Boolean = false, item: LemyItem = pose.item, draw: () -> Unit) {
        if (item.outfit == LemyOutfit.NONE) return
        if (glow && item.finish == Finish.GLOW) {
            val pulse = 0.75f + 0.25f * kotlin.math.sin(pose.time * 3f)
            fill.shader = RadialGradient(50f, 14f, 34f * pulse, intArrayOf(Color.argb(150, 255, 236, 140), Color.argb(0, 255, 236, 140)), null, Shader.TileMode.CLAMP)
            fill.alpha = 255; c.drawCircle(50f, 14f, 34f * pulse, fill); fill.shader = null
        }
        val m = LemyWardrobe.matrix(item, pose.time)
        if (m == null) { draw(); return }
        layerPaint.colorFilter = android.graphics.ColorMatrixColorFilter(m)
        c.saveLayer(-20f, -30f, 120f, 110f, layerPaint)
        draw()
        c.restore()
    }

    /** Twinkles round his hat for Sparkly and Rainbow items. */
    private fun sparkles(c: Canvas, t: Float) {
        for (i in 0 until 5) {
            val a = i * 1.257f + t * 0.6f
            val k = ((t * 1.3f + i * 0.37f) % 1f)
            val x = 50f + kotlin.math.cos(a) * 36f; val y = 14f + kotlin.math.sin(a) * 18f
            val r = 2.6f * kotlin.math.sin(k * PI_F)
            if (r <= 0.1f) continue
            fill(c, p("M0,-1 L0.25,-0.25 L1,0 L0.25,0.25 L0,1 L-0.25,0.25 L-1,0 L-0.25,-0.25 Z").let { base -> Path(base).apply { transform(android.graphics.Matrix().apply { setScale(r, r); postTranslate(x, y) }) } },
                Color.rgb(255, 240, 170))
        }
    }
    private const val PI_F = 3.1415927f

    private fun drawEar(c: Canvas, x: Float, s: Float, rot: Float) {
        c.save(); c.rotate(rot, x + 2f * s, 26f)
        val outer = p("M${x - 9 * s},27 C${x - 10 * s},14 ${x - 4 * s},7 ${x + 3 * s},9 C${x + 9 * s},11 ${x + 12 * s},18 ${x + 12 * s},24 Z")
        fill(c, outer, SPOT); stroke(c, outer, LINE, 1.6f)
        fill(c, p("M${x - 5 * s},24 C${x - 6 * s},16 ${x - 2 * s},12 ${x + 2 * s},13 C${x + 6 * s},14 ${x + 8 * s},19 ${x + 8 * s},23 Z"), PINK)
        c.restore()
    }

    private val eyeShaders = HashMap<Int, RadialGradient>()
    private fun eyeShader(x: Float, big: Float) = eyeShaders.getOrPut((x * 10 + big * 1000).toInt() + EYES.ordinal * 100_000) {
        RadialGradient(x, 41f - 8f * big + 16f * big * 0.62f, 9.6f * big, intArrayOf(EYES.iris, EYES.deep, Color.rgb(26, 14, 8)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    }

    private fun openEye(c: Canvas, x: Float, pose: Pose, big: Float = 1f, smallPupil: Boolean = false, tears: Boolean = false) {
        val lx = pose.lookX * 1.6f; val ly = pose.lookY * 1.4f
        // Blink squashes the eye towards its lower lid
        val open = (1f - pose.blink).coerceIn(0f, 1f)
        if (open < 0.18f) { stroke(c, p("M${x - 6},42 Q$x,45 ${x + 6},42"), INK, 2.4f); return }
        c.save(); c.scale(1f, open, x, 46f)
        fill.shader = eyeShader(x, big); fill.alpha = 255
        c.drawOval(RectF(x - 6.6f * big, 41f - 8f * big, x + 6.6f * big, 41f + 8f * big), fill); fill.shader = null
        val (prx, pry) = if (smallPupil) 2.0f to 2.4f else 3.2f to 4f
        oval(c, x + lx, 42.5f + ly, prx, pry, Color.rgb(18, 8, 4))
        oval(c, x - 2.2f * big + lx * 0.4f, 37.6f + ly * 0.4f, 2.6f * big, 2.9f * big, Color.WHITE)
        oval(c, x + 2.4f * big + lx * 0.4f, 44.5f + ly * 0.4f, 1.2f, 1.2f, Color.WHITE, 0.9f)
        stroke(c, p("M${x - 5},47.4 Q$x,49.6 ${x + 5},47.4"), Color.WHITE, 0.7f, 0.35f)
        if (tears) oval(c, x + 1.8f, 39.5f, 1.3f, 1.3f, Color.WHITE, 0.9f)
        c.restore()
    }

    private fun happyEye(c: Canvas, x: Float) = stroke(c, p("M${x - 6},43 Q$x,35 ${x + 6},43"), INK, 2.6f)
    private fun shutEye(c: Canvas, x: Float) = stroke(c, p("M${x - 6},42 Q$x,45 ${x + 6},42"), INK, 2.4f)

    private fun drawEyes(c: Canvas, pose: Pose) {
        when (pose.mood) {
            Mood.HAPPY, Mood.PROUD -> if (pose.wideEyes) { openEye(c, 37f, pose); openEye(c, 63f, pose) } else { happyEye(c, 37f); happyEye(c, 63f) }
            Mood.CHEEKY -> { openEye(c, 37f, pose); happyEye(c, 63f) }
            Mood.SLEEPY -> { shutEye(c, 37f); shutEye(c, 63f) }
            Mood.SURPRISED -> { openEye(c, 37f, pose, 1.12f, smallPupil = true); openEye(c, 63f, pose, 1.12f, smallPupil = true) }
            Mood.SAD -> { openEye(c, 37f, pose, 1.05f, tears = true); openEye(c, 63f, pose, 1.05f, tears = true) }
            Mood.ANGRY -> for (x in listOf(37f, 63f)) {
                fill.shader = eyeShader(x, 1f); fill.alpha = 255
                c.drawPath(p("M${x - 6},40 Q$x,37 ${x + 6},40 L${x + 6},44 Q$x,49 ${x - 6},44 Z"), fill); fill.shader = null
                oval(c, x + pose.lookX, 42.5f, 2.4f, 2.4f, Color.rgb(18, 8, 4)); oval(c, x - 2f, 41f, 1.1f, 1.1f, Color.WHITE)
            }
            else -> { openEye(c, 37f, pose); openEye(c, 63f, pose) }
        }
        when (pose.mood) {
            Mood.ANGRY -> stroke(c, p("M30,33 L42,36.5 M70,33 L58,36.5"), INK, 2.4f)
            Mood.SAD, Mood.WORRIED -> stroke(c, p("M31,33.5 Q36,31.5 42,29.5 M69,33.5 Q64,31.5 58,29.5"), INK, 1.8f)
            else -> {}
        }
    }

    private fun drawMouth(c: Canvas, pose: Pose) {
        if (pose.talk > 0.15f) {
            val h = 2f + pose.talk * 4.5f
            fill(c, p("M45.5,56 Q50,55 54.5,56 Q54,${56 + h} 50,${56 + h} Q46,${56 + h} 45.5,56 Z"), MOUTH)
            oval(c, 50f, 55.5f + h * 0.8f, 2.6f, h * 0.28f, TONGUE)
            return
        }
        val cat = p("M50,54.4 V56 M44,56 Q47,59.5 50,56 Q53,59.5 56,56")
        when (pose.mood) {
            Mood.HAPPY -> {
                val m = p("M45,55.6 Q50,63.5 55,55.6 Z"); fill(c, m, MOUTH); stroke(c, m, INK, 1.3f)
                fill(c, p("M47.3,58.6 Q50,57.2 52.7,58.6 Q51.6,61 50,61 Q48.4,61 47.3,58.6 Z"), TONGUE)
            }
            Mood.CHEEKY -> {
                stroke(c, cat, INK, 1.5f)
                val t = p("M51,57.6 Q51,62.5 54,62.3 Q56.6,62 55.6,57.4"); fill(c, t, TONGUE); stroke(c, t, INK, 1f)
            }
            Mood.SAD -> stroke(c, p("M45,60 Q50,55.5 55,60"), INK, 1.5f)
            Mood.WORRIED -> stroke(c, p("M44,59 Q46,57 48,59 Q50,61 52,59 Q54,57 56,59"), INK, 1.5f)
            Mood.SURPRISED -> { oval(c, 50f, 59f, 3f, 3.6f, MOUTH); ovalLine(c, 50f, 59f, 3f, 3.6f, INK, 1.3f) }
            Mood.ANGRY -> stroke(c, p("M46,59.5 Q50,57 54,59.5"), INK, 1.5f)
            Mood.SLEEPY -> oval(c, 50f, 58.4f, 1.8f, 1.4f, MOUTH)
            Mood.PROUD -> { stroke(c, cat, INK, 1.5f); stroke(c, p("M57,55 Q58.6,54 59.4,52.4"), INK, 1.5f) }
        }
    }

    private fun drawMoodExtras(c: Canvas, m: Mood, t: Float) {
        when (m) {
            Mood.SAD -> {
                val drip = (t * 0.6f) % 1f
                c.save(); c.translate(0f, drip * 8f)
                val tear = p("M30,46 q-2,5 0,7 q2,-2 0,-7 z"); fill(c, tear, Color.rgb(127, 196, 255), 1f - drip * 0.6f)
                c.restore()
            }
            Mood.WORRIED -> { val d = p("M80,24 q-3,6 0,8 q3,-2 0,-8 z"); fill(c, d, Color.rgb(159, 212, 255)); stroke(c, d, Color.rgb(74, 155, 224), 0.6f) }
            Mood.ANGRY -> {
                val k = (kotlin.math.sin(t * 10f) * 1.2f)
                c.save(); c.translate(k, 0f)
                stroke(c, p("M83,18 l4,-3 l-1,4 l4,-1 l-3,3"), Color.rgb(229, 72, 77), 1.8f); c.restore()
            }
            Mood.SLEEPY -> {
                text.color = Color.rgb(110, 107, 216)
                for (i in 0..1) {
                    val z = ((t * 0.5f + i * 0.5f) % 1f)
                    text.textSize = 6f + z * 5f; text.alpha = ((1f - z) * 255).toInt()
                    c.drawText("z", 78f + z * 10f, 22f - z * 16f, text)
                }
            }
            Mood.PROUD -> {
                val tw = 0.7f + 0.3f * kotlin.math.abs(kotlin.math.sin(t * 4f))
                c.save(); c.scale(tw, tw, 84f, 22f); fill(c, p("M84,18 l1.4,3 3,1.4 -3,1.4 -1.4,3 -1.4,-3 -3,-1.4 3,-1.4z"), Color.rgb(255, 200, 61)); c.restore()
                c.save(); c.scale(1.7f - tw, 1.7f - tw, 14f, 27f); fill(c, p("M14,24 l1,2 2,1 -2,1 -1,2 -1,-2 -2,-1 2,-1z"), Color.rgb(255, 200, 61)); c.restore()
            }
            Mood.SURPRISED -> stroke(c, p("M86,14 v8 M86,25.5 v0.6"), Color.rgb(229, 72, 77), 2.6f)
            else -> {}
        }
    }
}
