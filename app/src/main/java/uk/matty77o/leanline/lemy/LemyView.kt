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
 * Lemy the leopard cub and his cave, drawn entirely in code (no images to licence).
 * Design space is 160 x 130 units, scaled to the view.
 */
class LemyView(context: Context) : View(context) {
    enum class Phase { HIDDEN, EMERGING, OUT, RETREATING }

    var mood: Mood = Mood.HAPPY
        set(v) { field = v; moodSince = now() }
    var talkingUntil = 0L
    /** False = just Lemy, no cave or grass (e.g. on the lock screen). */
    var cave = true
    var onHidden: (() -> Unit)? = null
    var phase = Phase.HIDDEN
        private set

    private var phaseStart = 0L
    private var moodSince = 0L
    private val density = resources.displayMetrics.density
    private val wUnits = 200f
    private val hUnits = 130f

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    // Colours
    private val fur = Color.rgb(236, 172, 76)
    private val furDark = Color.rgb(205, 135, 45)
    private val cream = Color.rgb(255, 243, 222)
    private val spot = Color.rgb(92, 58, 30)
    private val ink = Color.rgb(40, 28, 22)
    private val pink = Color.rgb(242, 150, 160)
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

    override fun onAttachedToWindow() { super.onAttachedToWindow(); ticker.start() }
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

    private fun ease(x: Float) = (1 - (1 - x) * (1 - x) * (1 - x)).coerceIn(0f, 1f)

    @SuppressLint("DrawAllocation")
    override fun onDraw(c: Canvas) {
        val t = now()
        if (!cave) {
            // Just Lemy: the cub is about 90 x 95 units around (cx + 9, 88); fit that box into the view.
            val sc = width / 110f
            c.save(); c.scale(sc, sc); c.translate(5f, -30f)
            drawCub(c, 42f, t, crawling = false, dir = 1)
            c.restore(); return
        }
        val s = width / wUnits
        c.save(); c.scale(s, s)

        // Ground and grass tufts
        p.color = grass
        c.drawRoundRect(RectF(0f, 124f, 200f, 136f), 6f, 6f, p)
        // Cave (rock with a hole), dark inside
        p.color = caveDark; c.drawPath(opening, p)

        // Where is the cub? 0 = inside the cave, 1 = fully out
        val sincePhase = (t - phaseStart).toFloat()
        val out = when (phase) {
            Phase.HIDDEN -> 0f
            Phase.EMERGING -> ease(sincePhase / 1100f).also { if (it >= 1f) phase = Phase.OUT }
            Phase.OUT -> 1f
            Phase.RETREATING -> (1f - ease(sincePhase / 800f)).also {
                if (it <= 0f) { phase = Phase.HIDDEN; post { onHidden?.invoke() } }
            }
        }
        val crawling = phase == Phase.EMERGING || phase == Phase.RETREATING
        if (out > 0f) {
            c.save()
            c.clipOutPath(behindRock)
            val cx = 158f - 120f * out            // crawls all the way out to the left
            drawCub(c, cx, t, crawling, if (phase == Phase.RETREATING) -1 else 1)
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

    private fun drawCub(c: Canvas, cx: Float, t: Long, crawling: Boolean, dir: Int) {
        val sec = t / 1000f
        val m = mood
        val sinceMood = (t - moodSince) / 1000f
        // Body motion by mood
        var bob = sin(sec * 2f * PI.toFloat() * 0.5f) * 0.8f                       // breathing
        if (!crawling && m == Mood.HAPPY) bob -= abs(sin(sec * PI.toFloat() * 1.6f)) * 4f   // little hops
        if (!crawling && m == Mood.SURPRISED && sinceMood < 0.6f) bob -= sin(sinceMood / 0.6f * PI.toFloat()) * 10f
        if (crawling) bob += 3f
        val sad = m == Mood.SAD
        val headDrop = if (sad) 4f else if (m == Mood.PROUD) -3f else 0f
        val baseY = 104f + bob

        // Tail
        val wag = when (m) {
            Mood.HAPPY, Mood.CHEEKY, Mood.PROUD -> sin(sec * 9f) * 10f
            Mood.SAD, Mood.SLEEPY -> sin(sec * 1.2f) * 2f
            else -> sin(sec * 4f) * 5f
        }
        val tail = Path().apply {
            moveTo(cx + 26f, baseY - 2f)
            if (sad) cubicTo(cx + 40f, baseY + 6f, cx + 46f, baseY + 14f, cx + 52f + wag * 0.2f, baseY + 16f)
            else cubicTo(cx + 42f, baseY - 6f, cx + 44f, baseY - 26f, cx + 38f + wag, baseY - 32f)
        }
        stroke.color = fur; stroke.strokeWidth = 7f; c.drawPath(tail, stroke)
        val tip = FloatArray(2); android.graphics.PathMeasure(tail, false).let { pm -> pm.getPosTan(pm.length, tip, null) }
        p.color = spot; c.drawCircle(tip[0], tip[1], 4f, p)

        // Legs (alternate while crawling)
        val step = if (crawling) sin(sec * 18f) * 3f else 0f
        p.color = furDark
        listOf(cx - 12f to step, cx - 2f to -step, cx + 12f to -step, cx + 20f to step).forEach { (x, dy) ->
            c.drawRoundRect(RectF(x - 4f, baseY + 6f + dy.coerceAtMost(0f), x + 4f, baseY + 20f + dy.coerceAtMost(0f)), 4f, 4f, p)
            p.color = cream; c.drawOval(RectF(x - 5f, baseY + 16f + dy.coerceAtMost(0f), x + 5f, baseY + 21f + dy.coerceAtMost(0f)), p); p.color = furDark
        }

        // Body
        p.color = fur
        c.drawOval(RectF(cx - 18f, baseY - 14f, cx + 30f, baseY + 14f), p)
        p.color = cream
        c.drawOval(RectF(cx - 12f, baseY - 2f, cx + 18f, baseY + 13f), p)
        // Rosette spots
        stroke.color = spot; stroke.strokeWidth = 2f
        listOf(cx - 4f to baseY - 8f, cx + 8f to baseY - 10f, cx + 20f to baseY - 5f, cx + 14f to baseY + 1f, cx + 24f to baseY + 4f).forEach { (x, y) ->
            c.drawArc(RectF(x - 3.5f, y - 3f, x + 3.5f, y + 3f), 20f, 280f, false, stroke)
        }

        // Head
        val hx = cx - 16f
        val hy = baseY - 18f + headDrop
        // Ears
        val earDroop = if (sad || m == Mood.SLEEPY) 6f else 0f
        p.color = fur
        c.drawCircle(hx - 12f, hy - 13f + earDroop, 7f, p); c.drawCircle(hx + 12f, hy - 13f + earDroop, 7f, p)
        p.color = pink
        c.drawCircle(hx - 12f, hy - 13f + earDroop, 3.5f, p); c.drawCircle(hx + 12f, hy - 13f + earDroop, 3.5f, p)
        p.color = fur; c.drawCircle(hx, hy, 18f, p)
        // Forehead spots
        p.color = spot
        c.drawCircle(hx - 6f, hy - 12f, 1.6f, p); c.drawCircle(hx, hy - 14f, 1.6f, p); c.drawCircle(hx + 6f, hy - 12f, 1.6f, p)
        c.drawCircle(hx - 14f, hy - 2f, 1.4f, p); c.drawCircle(hx + 14f, hy - 2f, 1.4f, p)
        // Muzzle
        p.color = cream; c.drawOval(RectF(hx - 10f, hy + 1f, hx + 10f, hy + 15f), p)
        // Cheeks
        if (m == Mood.HAPPY || m == Mood.PROUD || m == Mood.CHEEKY) {
            p.color = Color.argb(110, 242, 120, 130)
            c.drawCircle(hx - 12f, hy + 6f, 3.5f, p); c.drawCircle(hx + 12f, hy + 6f, 3.5f, p)
        }

        drawEyes(c, hx, hy, t, m, sinceMood)

        // Nose
        p.color = ink
        c.drawPath(Path().apply { moveTo(hx - 3f, hy + 4f); lineTo(hx + 3f, hy + 4f); lineTo(hx, hy + 7f); close() }, p)

        // Mouth (opens while talking)
        val talking = t < talkingUntil
        val open = if (talking) (abs(sin(sec * 14f)) * 4f) else 0f
        stroke.color = ink; stroke.strokeWidth = 1.6f
        when {
            open > 0.8f -> { p.color = Color.rgb(140, 40, 50); c.drawOval(RectF(hx - 4f, hy + 8f, hx + 4f, hy + 9f + open), p) }
            m == Mood.ANGRY -> { // gritted teeth
                p.color = Color.WHITE; c.drawRoundRect(RectF(hx - 5f, hy + 9f, hx + 5f, hy + 13f), 1.5f, 1.5f, p)
                stroke.strokeWidth = 1f; c.drawRoundRect(RectF(hx - 5f, hy + 9f, hx + 5f, hy + 13f), 1.5f, 1.5f, stroke)
                c.drawLine(hx - 5f, hy + 11f, hx + 5f, hy + 11f, stroke); c.drawLine(hx, hy + 9f, hx, hy + 13f, stroke)
            }
            m == Mood.SAD || m == Mood.WORRIED -> c.drawArc(RectF(hx - 5f, hy + 9f, hx + 5f, hy + 15f), 200f, 140f, false, stroke)
            m == Mood.SURPRISED -> { p.color = Color.rgb(140, 40, 50); c.drawOval(RectF(hx - 3f, hy + 8f, hx + 3f, hy + 14f), p) }
            else -> {
                c.drawArc(RectF(hx - 6f, hy + 4f, hx, hy + 11f), 20f, 140f, false, stroke)
                c.drawArc(RectF(hx, hy + 4f, hx + 6f, hy + 11f), 20f, 140f, false, stroke)
                if (m == Mood.CHEEKY) { p.color = pink; c.drawOval(RectF(hx + 1f, hy + 9f, hx + 5f, hy + 14f), p) }
            }
        }
        // Whiskers
        stroke.strokeWidth = 0.8f; stroke.color = Color.argb(150, 60, 40, 30)
        c.drawLine(hx - 8f, hy + 8f, hx - 20f, hy + 6f, stroke); c.drawLine(hx - 8f, hy + 10f, hx - 20f, hy + 11f, stroke)
        c.drawLine(hx + 8f, hy + 8f, hx + 20f, hy + 6f, stroke); c.drawLine(hx + 8f, hy + 10f, hx + 20f, hy + 11f, stroke)

        // Extras by mood
        when (m) {
            Mood.SAD -> { // tear
                val ty = hy + 2f + ((sec * 12f) % 10f)
                p.color = Color.rgb(120, 190, 240); c.drawOval(RectF(hx - 9f, ty, hx - 6f, ty + 5f), p)
            }
            Mood.SLEEPY -> {
                p.color = Color.rgb(90, 90, 160); p.textSize = 10f; p.isFakeBoldText = true
                val z = (sec % 2f) / 2f
                c.drawText("z", hx + 16f + z * 8f, hy - 16f - z * 12f, p)
                p.textSize = 7f; c.drawText("z", hx + 12f + z * 6f, hy - 10f - z * 8f, p); p.isFakeBoldText = false
            }
            Mood.PROUD -> {
                p.color = Color.rgb(255, 200, 60)
                val tw = 1.5f + abs(sin(sec * 5f)) * 2f
                c.drawCircle(hx + 20f, hy - 20f, tw, p); c.drawCircle(hx - 22f, hy - 16f, tw * 0.7f, p)
            }
            Mood.SURPRISED -> {
                p.color = Color.rgb(230, 80, 60); p.textSize = 14f; p.isFakeBoldText = true
                c.drawText("!", hx + 18f, hy - 16f, p); p.isFakeBoldText = false
            }
            Mood.ANGRY -> { // steam puffs and red cheeks
                p.color = Color.argb(150, 235, 70, 60)
                c.drawCircle(hx - 12f, hy + 6f, 4f, p); c.drawCircle(hx + 12f, hy + 6f, 4f, p)
                p.color = Color.argb(170, 200, 200, 210)
                val puff = (sec * 1.5f) % 1f
                listOf(-16f, 16f).forEach { dx ->
                    c.drawCircle(hx + dx * (1f + puff * 0.4f), hy - 20f - puff * 12f, 3f + puff * 3f, p)
                }
            }
            Mood.WORRIED -> { // sweat drop
                p.color = Color.rgb(140, 200, 245); c.drawOval(RectF(hx + 14f, hy - 12f, hx + 18f, hy - 5f), p)
            }
            else -> {}
        }
    }

    private fun drawEyes(c: Canvas, hx: Float, hy: Float, t: Long, m: Mood, sinceMood: Float) {
        val blink = (t % 3700) < 130
        val lx = hx - 7f; val rx = hx + 7f; val ey = hy - 2f
        stroke.color = ink; stroke.strokeWidth = 2f
        fun happyArc(x: Float) = c.drawArc(RectF(x - 4f, ey - 3f, x + 4f, ey + 4f), 200f, 140f, false, stroke)
        fun openEye(x: Float, r: Float) {
            p.color = ink; c.drawOval(RectF(x - r * 0.8f, ey - r, x + r * 0.8f, ey + r), p)
            p.color = Color.WHITE; c.drawCircle(x - r * 0.25f, ey - r * 0.4f, r * 0.32f, p)
        }
        when {
            m == Mood.HAPPY || m == Mood.PROUD -> { happyArc(lx); happyArc(rx) }
            m == Mood.SLEEPY -> {
                c.drawLine(lx - 4f, ey + 1f, lx + 4f, ey + 1f, stroke); c.drawLine(rx - 4f, ey + 1f, rx + 4f, ey + 1f, stroke)
            }
            blink -> { c.drawLine(lx - 3.5f, ey, lx + 3.5f, ey, stroke); c.drawLine(rx - 3.5f, ey, rx + 3.5f, ey, stroke) }
            m == Mood.CHEEKY -> { openEye(lx, 3.8f); happyArc(rx) }            // wink
            m == Mood.SURPRISED -> { openEye(lx, 5f); openEye(rx, 5f) }
            m == Mood.ANGRY -> { // narrowed eyes
                p.color = ink; c.drawOval(RectF(lx - 3.2f, ey - 1.8f, lx + 3.2f, ey + 2.6f), p); c.drawOval(RectF(rx - 3.2f, ey - 1.8f, rx + 3.2f, ey + 2.6f), p)
            }
            else -> { openEye(lx, 3.8f); openEye(rx, 3.8f) }
        }
        if (m == Mood.ANGRY) {
            // Brows slanting down to the middle: proper cross
            stroke.strokeWidth = 2.2f
            c.drawLine(lx - 5f, ey - 10f, lx + 4f, ey - 6f, stroke)
            c.drawLine(rx - 4f, ey - 6f, rx + 5f, ey - 10f, stroke)
        }
        // Brows for sad / worried
        if (m == Mood.SAD || m == Mood.WORRIED) {
            stroke.strokeWidth = 1.6f
            c.drawLine(lx - 4f, ey - 8f, lx + 3f, ey - 10f, stroke)
            c.drawLine(rx - 3f, ey - 10f, rx + 4f, ey - 8f, stroke)
        }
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
