package uk.matty77o.leanline.lemy

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lemy the leopard cub and his cave, drawn entirely in code (see [LemyArt]). He breathes, blinks, looks about,
 * twitches his ears, wags his tail, reacts to mood changes with little bursts (hearts, sparkles, notes…) and wears
 * a seasonal outfit ([LemySeason]). Cave scene is 200 × 130 units.
 */
class LemyView(context: Context) : View(context) {
    enum class Phase { HIDDEN, EMERGING, OUT, RETREATING }
    /** One-off reactions anyone can trigger. */
    enum class Reaction { HEARTS, CONFETTI, STARS, NOTES, WAVE, JUMP, SPIN }

    var mood: Mood = Mood.HAPPY
        set(v) { val changed = v != field; field = v; moodSince = now(); describe(); if (changed && phase != Phase.HIDDEN) moodBurst(v) }
    /** What TalkBack says: who Lemy is, how they look and that a tap pets them. */
    private fun describe() {
        val feel = when (mood) { Mood.HAPPY -> "happy"; Mood.SAD -> "sad"; Mood.CHEEKY -> "cheeky"; Mood.SURPRISED -> "surprised"; Mood.PROUD -> "proud"
            Mood.WORRIED -> "worried"; Mood.SLEEPY -> "sleepy"; Mood.ANGRY -> "cross" }
        contentDescription = "${LemyName.value}, your leopard cub, looking $feel" + (if (pettable) ". Double tap to pet, three times for a trick" else "")
    }
    var talkingUntil = 0L
    /** False = just Lemy, no cave or grass (e.g. on the lock screen). */
    var cave = true
    /** Tap to pet him (in the app; not over other apps). */
    var pettable = false
        set(v) { field = v; describe(); if (v) setOnClickListener { pet() } else { setOnClickListener(null); isClickable = false } }
    /** What he's wearing; null = his chosen item, or his holiday outfit. */
    var item: LemyItem? = null
    /** Outfit and neck items; null = his own. */
    var bodyItem: LemyItem? = null
    var neckItem: LemyItem? = null
    /** Fur and eyes; null = this phone's Lemy. */
    var look: LemyLook? = null
    var onHidden: (() -> Unit)? = null
    var phase = Phase.HIDDEN
        private set

    private var phaseStart = 0L
    private var moodSince = 0L
    private val density = resources.displayMetrics.density
    private val wUnits = 200f
    private val hUnits = 130f
    private val reduced = runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    // Colours (cave)
    private val rock = Color.rgb(120, 118, 128)
    private val rockLight = Color.rgb(150, 148, 160)
    private val caveDark = Color.rgb(28, 24, 34)
    private val grass = Color.rgb(96, 160, 80)

    private val ticker = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { invalidate() }
    }

    private val rockPath = Path()
    private val opening = Path()
    private val rockWithHole = Path()
    /** Everything behind the rock face (including above the mound), minus the cave mouth. */
    private val behindRock = Path()

    // Idle life
    private val rnd = java.util.Random()
    private var nextBlink = 0L; private var blinkStart = -1000L; private var doubleBlink = false
    private var lookX = 0f; private var lookY = 0f; private var lookTX = 0f; private var lookTY = 0f; private var nextLook = 0L
    private var earStart = -1000L; private var earSide = 1
    private var reactStart = -10_000L; private var reaction: Reaction? = null

    private data class Bit(val kind: Int, val x: Float, val y: Float, val vx: Float, val vy: Float, val born: Long, val life: Long,
                           val color: Int, val spin: Float, val size: Float)
    private val bits = ArrayList<Bit>()
    private val partyColours = intArrayOf(Color.rgb(255, 92, 138), Color.rgb(255, 200, 61), Color.rgb(77, 182, 255), Color.rgb(123, 211, 137), Color.rgb(185, 140, 255))

    init { describe() }
    init {
        rockPath.apply {
            moveTo(104f, 130f)
            cubicTo(102f, 100f, 120f, 70f, 150f, 66f)
            cubicTo(178f, 62f, 200f, 80f, 200f, 94f)
            lineTo(200f, 130f); close()
        }
        opening.addOval(RectF(110f, 94f, 156f, 140f), Path.Direction.CW)
        rockWithHole.op(rockPath, opening, Path.Op.DIFFERENCE)
        val back = Path().apply {
            moveTo(104f, 130f); cubicTo(102f, 100f, 120f, 70f, 150f, 66f)
            lineTo(150f, -40f); lineTo(210f, -40f); lineTo(210f, 140f); lineTo(104f, 140f); close()
        }
        behindRock.op(back, opening, Path.Op.DIFFERENCE)
    }

    private fun now() = SystemClock.uptimeMillis()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (!cave) {
            // Square, sized by the parent: Lemy on his own, centred.
            val side = minOf(MeasureSpec.getSize(widthMeasureSpec).takeIf { it > 0 } ?: Int.MAX_VALUE,
                MeasureSpec.getSize(heightMeasureSpec).takeIf { it > 0 } ?: Int.MAX_VALUE).let { if (it == Int.MAX_VALUE) (150 * density).toInt() else it }
            setMeasuredDimension(side, side); return
        }
        setMeasuredDimension((wUnits * 0.85f * density).toInt(), (hUnits * 0.85f * density).toInt())
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!reduced) ticker.start() }
    override fun onDetachedFromWindow() { ticker.cancel(); super.onDetachedFromWindow() }

    fun emerge() {
        if (phase == Phase.OUT || phase == Phase.EMERGING) return
        phase = Phase.EMERGING; phaseStart = now(); invalidate()
    }

    fun retreat() {
        if (phase == Phase.HIDDEN || phase == Phase.RETREATING) return
        phase = Phase.RETREATING; phaseStart = now(); invalidate()
    }

    fun showInstantly() { phase = Phase.OUT; phaseStart = now() - 2000; invalidate() }

    /** A one-off reaction: hearts, confetti, a wave, a jump… */
    fun react(r: Reaction) {
        if (reduced) return
        reaction = r; reactStart = now()
        when (r) {
            Reaction.HEARTS -> burst(0, 5)
            Reaction.CONFETTI -> burst(2, 26)
            Reaction.STARS -> burst(1, 8)
            Reaction.NOTES -> burst(3, 4)
            else -> {}
        }
        invalidate()
    }

    /** Tapping: a happy squish and a couple of hearts. Three quick taps: a trick. */
    private var taps = 0; private var lastTap = 0L
    fun pet() {
        val t = now(); taps = if (t - lastTap < 600) taps + 1 else 1; lastTap = t
        if (taps >= 3) { taps = 0; LemyTrick.open(context).randomOrNull()?.let { perform(it); return } }
        react(Reaction.HEARTS); performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
    }

    // ---------- tricks ----------
    var trick: LemyTrick? = null; private set
    private var trickStart = 0L
    /** Lemy does a trick (dance, juggle, backflip…). */
    fun perform(tr: LemyTrick) {
        if (reduced) return
        trick = tr; trickStart = now()
        when (tr) {
            LemyTrick.DANCE -> burst(3, 6)
            LemyTrick.FLEX -> burst(1, 8)
            LemyTrick.FIREWORKS -> { burst(2, 30); burst(1, 10) }
            LemyTrick.BACKFLIP -> burst(1, 5)
            else -> {}
        }
        performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        invalidate()
    }
    private var shiftX = 0f; private var flipRot = 0f; private var fade = 1f
    private var fwDone = 0

    private fun moodBurst(m: Mood) {
        if (reduced) return
        when (m) {
            Mood.HAPPY -> burst(0, 3)
            Mood.PROUD -> { burst(1, 6); burst(2, 14) }
            Mood.CHEEKY -> burst(3, 3)
            Mood.ANGRY -> burst(4, 4)
            else -> {}
        }
    }

    /** kind: 0 heart, 1 star, 2 confetti, 3 note, 4 steam puff. Coordinates are in Lemy's art space. */
    private fun burst(kind: Int, n: Int) {
        val t = now()
        repeat(n) { i ->
            val (x, y, vx, vy) = when (kind) {
                2 -> listOf(50f + (rnd.nextFloat() - 0.5f) * 20f, 20f, (rnd.nextFloat() - 0.5f) * 90f, -50f - rnd.nextFloat() * 50f)
                4 -> listOf(if (i % 2 == 0) 24f else 76f, 18f, (if (i % 2 == 0) -6f else 6f), -22f)
                1 -> { val a = (i / n.toFloat()) * 6.283f; listOf(50f, 40f, kotlin.math.cos(a) * 55f, kotlin.math.sin(a) * 55f) }
                else -> listOf(30f + rnd.nextFloat() * 40f, 18f, (rnd.nextFloat() - 0.5f) * 20f, -26f - rnd.nextFloat() * 14f)
            }
            bits += Bit(kind, x, y, vx, vy, t + i * (if (kind == 2) 0L else 90L), if (kind == 2) 1600L else 1300L,
                if (kind == 0) Color.rgb(255, 77, 120) else if (kind == 1) Color.rgb(255, 200, 61) else if (kind == 3) Color.rgb(123, 92, 255)
                else if (kind == 4) Color.argb(200, 210, 210, 220) else partyColours[rnd.nextInt(partyColours.size)],
                (rnd.nextFloat() - 0.5f) * 720f, 0.8f + rnd.nextFloat() * 0.5f)
        }
        if (bits.size > 120) bits.subList(0, bits.size - 120).clear()
    }

    private fun ease(x: Float) = (1 - (1 - x) * (1 - x) * (1 - x)).coerceIn(0f, 1f)

    /** Works out this frame's pose from the mood, the clock and any reaction. */
    private fun pose(t: Long, walking: Boolean): LemyArt.Pose {
        val sec = (t % 1_000_000L) / 1000f
        val m = mood
        val since = (t - moodSince) / 1000f
        if (reduced) { val l0 = look ?: LemySeason.dressed(LemyLook.current)
            return LemyArt.Pose(mood = m, item = item ?: LemySeason.outfit(), bodyItem = bodyItem ?: l0.body, neckItem = neckItem ?: l0.neck,
                faceItem = l0.face, backItem = l0.back, handItem = l0.hand, feetItem = l0.feet, time = sec, look = look) }
        // Blinks (sometimes twice), not while his eyes are already shut
        if (t >= nextBlink) { blinkStart = t; doubleBlink = rnd.nextFloat() < 0.2f; nextBlink = t + 2200 + rnd.nextInt(3200) }
        val bt = (t - blinkStart).toFloat()
        val blink = when { bt < 140 -> kotlin.math.sin(bt / 140f * PI.toFloat()); doubleBlink && bt in 220f..360f -> kotlin.math.sin((bt - 220f) / 140f * PI.toFloat()); else -> 0f }
        // Looks about now and then
        if (t >= nextLook) { lookTX = (rnd.nextFloat() - 0.5f) * 1.6f; lookTY = (rnd.nextFloat() - 0.5f) * 0.8f; nextLook = t + 1500 + rnd.nextInt(2500) }
        if (m == Mood.WORRIED && rnd.nextFloat() < 0.02f) lookTX = -lookTX
        lookX += (lookTX - lookX) * 0.12f; lookY += (lookTY - lookY) * 0.12f
        // Ear twitches
        if (rnd.nextFloat() < 0.004f && t - earStart > 1200) { earStart = t; earSide = if (rnd.nextBoolean()) 1 else -1 }
        val et = (t - earStart) / 260f
        val twitch = if (et in 0f..1f) kotlin.math.sin(et * PI.toFloat() * 2f) * 12f else 0f

        var bounce = 0f; var stretch = 1f + 0.018f * kotlin.math.sin(sec * 2.4f); var tilt = kotlin.math.sin(sec * 0.8f) * 2.5f
        var wag = kotlin.math.sin(sec * 3f) * 6f
        var wave = 0f; var swing = 0f; var cheer = 0f
        when (m) {
            Mood.HAPPY -> { bounce = -kotlin.math.abs(kotlin.math.sin(sec * 3.2f)) * 3.5f * (if ((sec % 4f) < 2f) 1f else 0.2f); wag = kotlin.math.sin(sec * 10f) * 12f }
            Mood.CHEEKY -> { tilt = 8f + kotlin.math.sin(sec * 2f) * 3f; wag = kotlin.math.sin(sec * 9f) * 12f }
            Mood.PROUD -> { stretch += 0.03f; wag = kotlin.math.sin(sec * 7f) * 10f; cheer = (1f - since / 1.4f).coerceIn(0f, 1f) }
            Mood.SAD -> { stretch -= 0.03f; tilt = -6f; wag = kotlin.math.sin(sec * 1.2f) * 2f }
            Mood.SLEEPY -> { tilt = kotlin.math.sin(sec * 0.6f) * 7f; stretch = 1f + 0.03f * kotlin.math.sin(sec * 1.2f); wag = 0f }
            Mood.SURPRISED -> { if (since < 0.6f) bounce = -kotlin.math.sin(since / 0.6f * PI.toFloat()) * 12f; wag = kotlin.math.sin(sec * 16f) * 4f }
            Mood.ANGRY -> { tilt = kotlin.math.sin(sec * 30f) * (if (since < 0.8f) 3f else 0.6f); wag = if ((sec % 1.2f) < 0.15f) 18f else 0f }
            Mood.WORRIED -> { tilt = kotlin.math.sin(sec * 1.4f) * 4f; wag = kotlin.math.sin(sec * 5f) * 3f }
        }
        // A squash-and-stretch pop whenever his mood changes
        if (since < 0.45f) stretch *= 1f + 0.14f * kotlin.math.sin(since / 0.45f * PI.toFloat() * 2f) * (1f - since / 0.45f)
        if (walking) { bounce = -kotlin.math.abs(kotlin.math.sin(sec * 9f)) * 5f; tilt = kotlin.math.sin(sec * 9f) * 5f }
        // Reactions on top
        val rt = (t - reactStart) / 1000f
        var spin = 0f
        when (reaction) {
            Reaction.WAVE -> if (rt < 1.8f) { wave = minOf(1f, rt * 5f, (1.8f - rt) * 5f); swing = kotlin.math.sin(rt * 14f) * 22f }
            Reaction.JUMP, Reaction.CONFETTI -> if (rt < 0.7f) { bounce = -kotlin.math.sin(rt / 0.7f * PI.toFloat()) * 16f; cheer = kotlin.math.sin(rt / 0.7f * PI.toFloat()) }
            Reaction.HEARTS -> if (rt < 0.5f) stretch *= 1f - 0.1f * kotlin.math.sin(rt / 0.5f * PI.toFloat())
            Reaction.SPIN -> if (rt < 0.8f) spin = ease(rt / 0.8f) * 360f
            else -> {}
        }
        // Tricks on top of everything
        var prop = 0; var propT = 0f; var moodNow = m; var blinkNow = blink
        shiftX = 0f; flipRot = 0f; fade = 1f
        val tr = trick
        if (tr != null) {
            val k = (t - trickStart).toFloat() / tr.ms
            if (k >= 1f) trick = null else {
                val tau = 2f * PI.toFloat()
                when (tr) {
                    LemyTrick.DANCE -> { cheer = (kotlin.math.sin(k * tau * 4) + 1f) / 2f; tilt = kotlin.math.sin(k * tau * 4) * 10f
                        bounce = -kotlin.math.abs(kotlin.math.sin(k * tau * 4)) * 6f; shiftX = kotlin.math.sin(k * tau * 2) * 8f; moodNow = Mood.HAPPY }
                    LemyTrick.JUGGLE -> { prop = 2; propT = k * tr.ms / 1000f; cheer = 0.35f + 0.1f * kotlin.math.sin(k * tau * 6); lookY = -1f; moodNow = Mood.HAPPY }
                    LemyTrick.BACKFLIP -> { bounce = -kotlin.math.sin(k * PI.toFloat()) * 30f; flipRot = -360f * ease(k); cheer = kotlin.math.sin(k * PI.toFloat()); moodNow = Mood.SURPRISED }
                    LemyTrick.SKATE -> { prop = 1; propT = k * tr.ms / 1000f; shiftX = kotlin.math.sin(k * tau * 1.5f) * 20f; tilt = kotlin.math.cos(k * tau * 1.5f) * 7f; moodNow = Mood.CHEEKY }
                    LemyTrick.YOGA -> { cheer = minOf(1f, k * 4f, (1f - k) * 4f); stretch *= 1f + 0.08f * cheer; blinkNow = 1f; tilt = 0f; moodNow = Mood.HAPPY }
                    LemyTrick.FLEX -> { cheer = 0.75f + 0.1f * kotlin.math.sin(k * tau * 5); stretch *= 1.04f; bounce = -kotlin.math.abs(kotlin.math.sin(k * tau * 2)) * 3f; moodNow = Mood.PROUD }
                    LemyTrick.MAGIC -> { prop = 3; propT = k; fade = if (k in 0.42f..0.62f) 0f else 1f
                        if (k > 0.62f) { wave = minOf(1f, (k - 0.62f) * 8f); swing = kotlin.math.sin(k * 40f) * 22f }; moodNow = Mood.CHEEKY }
                    LemyTrick.MOONWALK -> { shiftX = 22f - 44f * k; bounce = -kotlin.math.abs(kotlin.math.sin(k * tau * 6)) * 2f; tilt = -6f; moodNow = Mood.CHEEKY }
                    LemyTrick.ZOOMIES -> { shiftX = kotlin.math.sin(k * tau * 3) * 32f; bounce = -kotlin.math.abs(kotlin.math.sin(k * tau * 9)) * 6f
                        tilt = kotlin.math.cos(k * tau * 3) * 12f; moodNow = Mood.SURPRISED }
                    LemyTrick.FIREWORKS -> { cheer = kotlin.math.abs(kotlin.math.sin(k * tau * 1.5f)); bounce = -cheer * 6f; moodNow = Mood.PROUD
                        val shot = (k * 3).toInt(); if (shot > fwDone) { fwDone = shot; burst(2, 22); burst(1, 8) } }
                    LemyTrick.SPIN -> lastSpinOverride = ease(k) * 720f
                    LemyTrick.SLEEP -> { moodNow = Mood.SLEEPY; tilt = kotlin.math.sin(k * tau) * 8f; stretch *= 0.95f }
                }
            }
            if (trick == null) fwDone = 0
        }

        // Fresh out of the cave: a little wave hello
        if (phase == Phase.OUT && t - phaseStart in 0..1800 && cave) { val w = (t - phaseStart) / 1000f; wave = minOf(1f, w * 5f, (1.8f - w) * 5f); swing = kotlin.math.sin(w * 14f) * 22f }
        lastSpin = if (lastSpinOverride != 0f) lastSpinOverride else spin; lastSpinOverride = 0f
        val talk = if (t < talkingUntil) kotlin.math.abs(kotlin.math.sin(sec * 14f)) else 0f
        val lk = look ?: LemySeason.dressed(LemyLook.current)
        return LemyArt.Pose(mood = moodNow, item = item ?: LemySeason.outfit(), bodyItem = bodyItem ?: lk.body, neckItem = neckItem ?: lk.neck,
            faceItem = lk.face, backItem = lk.back, handItem = lk.hand, feetItem = lk.feet, prop = prop, propT = propT,
            blink = blinkNow, lookX = lookX, lookY = lookY, talk = talk, bounce = bounce, stretch = stretch, headTilt = tilt, tailWag = wag,
            earL = if (earSide > 0) twitch else 0f, earR = if (earSide < 0) -twitch else 0f, wave = wave, waveSwing = swing, cheer = cheer, time = sec, look = look)
    }
    private var lastSpin = 0f
    private var lastSpinOverride = 0f
    private var landed = false
    /** A little puff of dust either side of his feet when he lands. */
    private fun dust() {
        val t = now()
        repeat(6) { i ->
            val side = if (i % 2 == 0) -1f else 1f
            bits += Bit(4, 50f + side * 14f, 92f, side * (18f + rnd.nextFloat() * 22f), -8f - rnd.nextFloat() * 8f, t + i * 25L, 600L,
                Color.argb(170, 200, 190, 170), 0f, 1f)
        }
    }

    private fun drawLemy(c: Canvas, t: Long, walking: Boolean, lift: Float = 0f, squash: Float = 1f, roll: Float = 0f) {
        var pose = pose(t, walking)
        if (lift != 0f || squash != 1f || roll != 0f)
            pose = pose.copy(bounce = pose.bounce + lift, stretch = pose.stretch * squash, headTilt = pose.headTilt + roll)
        c.save()
        if (shiftX != 0f) c.translate(shiftX, 0f)
        if (flipRot != 0f) c.rotate(flipRot, 50f, 62f)
        if (lastSpin != 0f) c.scale(kotlin.math.cos(lastSpin * PI.toFloat() / 180f), 1f, 50f, 50f)
        if (fade < 1f) c.saveLayerAlpha(-40f, -40f, 140f, 140f, (fade * 255).toInt())
        LemyArt.draw(c, pose)
        if (fade < 1f) c.restore()
        c.restore()
        drawBits(c, t)
    }

    private fun drawBits(c: Canvas, t: Long) {
        if (bits.isEmpty()) return
        val it = bits.iterator()
        while (it.hasNext()) {
            val b = it.next()
            val age = (t - b.born).toFloat()
            if (age < 0) continue
            if (age > b.life) { it.remove(); continue }
            val k = age / 1000f; val life = age / b.life
            val g = if (b.kind == 2) 120f else 0f
            val x = b.x + b.vx * k + (if (b.kind == 0 || b.kind == 3) kotlin.math.sin(k * 6f) * 3f else 0f)
            val y = b.y + b.vy * k + 0.5f * g * k * k
            p.color = b.color; p.alpha = ((1f - life * life) * Color.alpha(b.color)).toInt()
            c.save(); c.translate(x, y)
            when (b.kind) {
                0 -> { c.scale(b.size * (0.6f + 0.4f * ease(life * 4f)), b.size * (0.6f + 0.4f * ease(life * 4f)))
                    c.drawPath(heartPath, p) }
                1 -> { c.rotate(b.spin * k); c.scale(b.size, b.size); c.drawPath(starPath, p) }
                2 -> { c.rotate(b.spin * k); c.drawRect(-1.6f, -2.6f, 1.6f, 2.6f, p) }
                3 -> { p.textSize = 9f * b.size; c.drawText(if (b.spin > 0) "♪" else "♫", 0f, 0f, p) }
                4 -> c.drawCircle(0f, 0f, 3f + life * 5f, p)
            }
            c.restore()
        }
    }
    private val heartPath = Path().apply { moveTo(0f, 3f); cubicTo(-7f, -2f, -4f, -8f, 0f, -4f); cubicTo(4f, -8f, 7f, -2f, 0f, 3f); close() }
    private val starPath = Path().apply {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 4.5f else 1.8f; val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5
            if (i == 0) moveTo(r * kotlin.math.cos(a), r * kotlin.math.sin(a)) else lineTo(r * kotlin.math.cos(a), r * kotlin.math.sin(a))
        }; close()
    }

    @SuppressLint("DrawAllocation")
    override fun onDraw(c: Canvas) {
        val t = now()
        if (!cave) {
            // Just Lemy: the art box (−8..108 × −12..104) fitted into the square view.
            val sc = minOf(width, height) / 116f
            c.save(); c.translate((width - 116f * sc) / 2f, (height - 116f * sc) / 2f); c.scale(sc, sc); c.translate(8f, 12f)
            drawLemy(c, t, walking = false)
            c.restore(); return
        }
        val s = width / wUnits
        c.save(); c.scale(s, s)

        // Ground
        p.color = grass; p.alpha = 255
        c.drawRoundRect(RectF(0f, 124f, 200f, 136f), 6f, 6f, p)
        // Cave (rock with a hole), dark inside
        p.color = caveDark; c.drawPath(opening, p)

        // Coming out: eyes glint in the dark, he peeks out of the cave mouth, leaps out in an arc, lands with a squish
        // and a puff of dust, then waves. Going back: a hop back into the cave and a last blink in the dark.
        val since = (t - phaseStart).toFloat()
        var cx = -1f; var lift = 0f; var squash = 1f; var roll = 0f; var eyesInCave = 0f
        val home = 45f; val mouth = 133f
        when (phase) {
            Phase.HIDDEN -> {}
            Phase.OUT -> cx = home
            Phase.EMERGING -> if (reduced) { phase = Phase.OUT; phaseStart = t - 2000; cx = home } else when {
                since < 550f -> eyesInCave = kotlin.math.sin(since / 550f * PI.toFloat())
                since < 950f -> { val k = (since - 550f) / 400f; cx = mouth + 20f - 20f * ease(k); lift = 10f * (1f - ease(k)) }   // peek up into the mouth
                since < 1550f -> {                                                                     // leap out
                    val k = (since - 950f) / 600f
                    cx = mouth + (home - mouth) * k
                    lift = -kotlin.math.sin(k * PI.toFloat()) * 42f
                    squash = if (k < 0.15f) 0.82f + k * 1.2f else 1.08f - 0.08f * k
                    roll = kotlin.math.sin(k * PI.toFloat()) * -14f
                }
                since < 1900f -> {                                                                     // land
                    if (!landed) { landed = true; dust() }
                    val k = (since - 1550f) / 350f
                    cx = home; squash = 1f - 0.22f * kotlin.math.sin(k * PI.toFloat()) * (1f - k * 0.3f)
                }
                else -> { phase = Phase.OUT; phaseStart = t; cx = home; landed = false }
            }
            Phase.RETREATING -> if (reduced) { phase = Phase.HIDDEN; post { onHidden?.invoke() } } else when {
                since < 650f -> {                                                                      // hop back in
                    val k = since / 650f
                    cx = home + (mouth + 10f - home) * ease(k)
                    lift = -kotlin.math.sin(k * PI.toFloat()) * 30f; roll = kotlin.math.sin(k * PI.toFloat()) * 12f
                    squash = 1f - 0.1f * kotlin.math.sin(k * PI.toFloat() * 2f)
                }
                since < 1000f -> { val k = (since - 650f) / 350f; cx = mouth + 10f + 50f * ease(k); lift = 18f * ease(k) }
                since < 1400f -> eyesInCave = kotlin.math.sin((since - 1000f) / 400f * PI.toFloat())
                else -> { phase = Phase.HIDDEN; post { onHidden?.invoke() } }
            }
        }
        if (eyesInCave > 0f) {
            // Two glinting eyes in the dark
            p.color = Color.rgb(255, 214, 120); p.alpha = (eyesInCave * 255).toInt()
            val blink = if ((t / 120) % 9 == 0L) 0.2f else 1f
            c.drawOval(RectF(124f, 113f - 2.6f * blink, 129f, 113f + 2.6f * blink), p)
            c.drawOval(RectF(137f, 113f - 2.6f * blink, 142f, 113f + 2.6f * blink), p)
            p.color = Color.WHITE; c.drawCircle(127.6f, 112f, 0.9f, p); c.drawCircle(140.6f, 112f, 0.9f, p)
            p.alpha = 255
        }
        val walking = false
        if (cx >= 0f) {
            c.save()
            c.clipOutPath(behindRock)
            val sc = 0.72f
            c.translate(cx - 50f * sc, 124f - 96f * sc); c.scale(sc, sc)
            drawLemy(c, t, walking, lift, squash, roll)
            c.restore()
        }

        // Rock drawn last so the cub appears from behind it
        p.color = rock; c.drawPath(rockWithHole, p)
        p.color = rockLight
        c.drawOval(RectF(156f, 72f, 178f, 80f), p)
        c.drawOval(RectF(170f, 100f, 190f, 107f), p)
        stroke.color = Color.rgb(90, 88, 98); stroke.strokeWidth = 2f
        c.drawArc(RectF(110f, 94f, 156f, 140f), 180f, 180f, false, stroke)
        c.restore()
    }
}

/** White speech bubble with a little tail pointing down-right towards Lemy. */
class BubbleDrawable(private val density: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(6f * density, 0f, 2f * density, Color.argb(70, 0, 0, 0)) }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = Color.rgb(236, 172, 76) }
    val tail = 12f * density
    override fun draw(canvas: Canvas) {
        val b = bounds
        val r = 18f * density
        val body = RectF(b.left + 4f * density, b.top + 4f * density, b.right - 4f * density, b.bottom - tail)
        val path = Path().apply {
            addRoundRect(body, r, r, Path.Direction.CW)
            // Point at Lemy's head (about 150 dp in from the right edge, where he sits once out of the cave)
            val tx = maxOf(body.left + 24f * density, body.right - 150f * density)
            moveTo(tx - 10f * density, body.bottom - 1f); lineTo(tx + 14f * density, b.bottom.toFloat() - 2f); lineTo(tx + 10f * density, body.bottom - 1f); close()
        }
        canvas.drawPath(path, fill); canvas.drawPath(path, border)
    }
    override fun setAlpha(alpha: Int) { fill.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Speech bubble above, Lemy and his cave below. Used by the overlay and the in-app preview. */
class LemyStage(context: Context) : LinearLayout(context) {
    /** In a conversation the bubble stays up until the next line instead of fading. */
    var sticky = false
    val lemy = LemyView(context)
    val bubble = TextView(context)
    /** Little buttons under the speech bubble, e.g. "Log it (1,139 kcal)". */
    val actions = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.END; visibility = GONE }
    private val density = resources.displayMetrics.density
    private val hideBubble = Runnable {
        bubble.animate().alpha(0f).setDuration(250).withEndAction { bubble.visibility = GONE }.start()
        actions.visibility = GONE
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.END
        val bg = BubbleDrawable(density)
        bubble.background = bg
        val pad = (16 * density).toInt()
        bubble.setPadding(pad, (12 * density).toInt(), pad, (12 * density + bg.tail).toInt())
        bubble.setTextColor(Color.rgb(35, 30, 28))
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        bubble.setLineSpacing(0f, 1.15f)
        bubble.maxWidth = (300 * density).toInt()
        bubble.ellipsize = TextUtils.TruncateAt.END
        bubble.maxLines = 9
        bubble.visibility = GONE
        // Buttons sit just above the bubble so its tail still points at Lemy.
        addView(actions, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = (10 * density).toInt(); bottomMargin = (4 * density).toInt() })
        addView(bubble, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = (6 * density).toInt() })
        // The top of Lemy's view is empty sky (room to hop), so tuck him up under the bubble:
        // the bubble's tail then ends just above his head, like he's the one talking.
        addView(lemy, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = -(44 * density).toInt() })
        bubble.setOnClickListener { removeCallbacks(hideBubble); hideBubble.run() }
    }

    fun say(line: Line, buttons: List<Pair<String, () -> Unit>> = emptyList()) {
        // Plus: Lemy says it out loud too, if that's switched on.
        if (runCatching { uk.matty77o.leanline.plus.Plus.active.value }.getOrDefault(false) && uk.matty77o.leanline.motivate.LemySounds.voiceInApp(context))
            uk.matty77o.leanline.motivate.LemyVoice.say(context, line.text)
        actions.removeAllViews()
        buttons.take(3).forEach { (label, onClick) ->
            actions.addView(TextView(context).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                val padH = (12 * density).toInt(); val padV = (7 * density).toInt()
                setPadding(padH, padV, padH, padV)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 40 * density; setColor(Color.rgb(205, 120, 30))
                }
                setOnClickListener { onClick() }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = (6 * density).toInt() })
        }
        actions.visibility = if (buttons.isEmpty()) GONE else VISIBLE
        lemy.mood = line.mood
        bubble.text = line.text
        bubble.alpha = 0f; bubble.visibility = VISIBLE
        bubble.animate().alpha(1f).setDuration(200).start()
        val readMs = (line.text.length * 55L + 2500L + if (buttons.isNotEmpty()) 6000L else 0L).coerceIn(5000L, 20000L)
        lemy.talkingUntil = SystemClock.uptimeMillis() + minOf(2500L, line.text.length * 35L)
        removeCallbacks(hideBubble); if (!sticky) postDelayed(hideBubble, readMs)
    }

    fun quiet() { removeCallbacks(hideBubble); bubble.visibility = GONE; actions.visibility = GONE }
}
