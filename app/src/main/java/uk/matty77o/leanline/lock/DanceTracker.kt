package uk.matty77o.leanline.lock

import kotlin.math.sqrt

/**
 * Times a dance session from movement, either the camera's view of your body or the phone's motion sensor (phone in a
 * pocket). Each second is still, light, moderate or vigorous, judged over the last 5 seconds so a single big arm
 * swing doesn't count as vigorous. Only moving seconds count as dancing. Calories use Compendium of Physical
 * Activities values (light ≈ 3.0 MET, moderate ≈ 5.0, vigorous ≈ 7.3), above resting, like Leanline's other workouts.
 *
 * Pocket: ENMO (how much the phone's acceleration exceeds gravity), with the hip cut-points from Hildebrand et al.
 * 2014 (moderate from 69 mg, vigorous from 259 mg). Camera: how much your whole body moves up and down (your hips,
 * which is what makes dancing hard work) together with how much your arms and legs move. Arms alone can't make it vigorous.
 */
class DanceTracker {
    enum class Level(val label: String, val met: Double) { STILL("Still", 1.0), LIGHT("Light", 3.0), MODERATE("Moderate", 5.0), VIGOROUS("Vigorous", 7.3) }

    val seconds = LongArray(Level.entries.size)
    var current = Level.STILL; private set
    private var secondStart = -1L
    private var lastSeenMs = 0L

    val danceSeconds get() = seconds[1] + seconds[2] + seconds[3]
    fun secondsAt(l: Level) = seconds[l.ordinal]
    fun kcal(kg: Double) = Level.entries.sumOf { (it.met - 1.0) * kg * seconds[it.ordinal] / 3600.0 }
    /** The level you spent longest at (for the diary's intensity). */
    fun main(): Level = listOf(Level.LIGHT, Level.MODERATE, Level.VIGOROUS).maxByOrNull { seconds[it.ordinal] } ?: Level.LIGHT

    // Last 5 seconds of measurements.
    private val window = ArrayDeque<DoubleArray>()
    private fun push(v: DoubleArray) { window.addLast(v); while (window.size > 5) window.removeFirst() }
    private fun avg(i: Int) = if (window.isEmpty()) 0.0 else window.sumOf { it[i] } / window.size

    private fun tick(nowMs: Long, measure: () -> DoubleArray?, classify: () -> Level) {
        if (secondStart < 0) { secondStart = nowMs; return }
        while (nowMs - secondStart >= 1000) {
            val m = measure()
            current = if (m == null) { window.clear(); Level.STILL } else { push(m); classify() }
            seconds[current.ordinal]++
            secondStart += 1000
            resetSecond()
        }
    }

    // ---------------- camera ----------------
    private fun d(a: Pt?, b: Pt?): Double = if (a == null || b == null || a.seen < 0.5f || b.seen < 0.5f) 0.0
        else sqrt(((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)).toDouble())

    // Per second: the spread of each hand, knee and foot, and how far the hips move up and down.
    private val minX = FloatArray(6); private val maxX = FloatArray(6); private val minY = FloatArray(6); private val maxY = FloatArray(6)
    private val have = BooleanArray(6)
    private var hipMin = Float.NaN; private var hipMax = Float.NaN
    private var torsoSum = 0.0; private var torsoN = 0
    private var accelSum = 0.0; private var accelN = 0

    private fun resetSecond() {
        have.fill(false); hipMin = Float.NaN; hipMax = Float.NaN; torsoSum = 0.0; torsoN = 0; accelSum = 0.0; accelN = 0
    }

    /** One camera frame. Everything is measured in torso lengths, so how far you stand from the phone doesn't matter. */
    fun feed(b: Body, nowMs: Long) {
        val torso = listOf(d(b.lShoulder, b.lHip), d(b.rShoulder, b.rHip)).filter { it > 0 }.average().takeIf { !it.isNaN() && it > 1 }
        if (torso != null) {
            lastSeenMs = nowMs; torsoSum += torso; torsoN++
            listOf(b.lWrist, b.rWrist, b.lKnee, b.rKnee, b.lAnkle, b.rAnkle).forEachIndexed { i, p ->
                if (p != null && p.seen >= 0.5f) {
                    if (!have[i]) { have[i] = true; minX[i] = p.x; maxX[i] = p.x; minY[i] = p.y; maxY[i] = p.y }
                    else { minX[i] = minOf(minX[i], p.x); maxX[i] = maxOf(maxX[i], p.x); minY[i] = minOf(minY[i], p.y); maxY[i] = maxOf(maxY[i], p.y) }
                }
            }
            val hips = listOfNotNull(b.lHip?.takeIf { it.seen >= 0.5f }, b.rHip?.takeIf { it.seen >= 0.5f })
            if (hips.isNotEmpty()) {
                val y = hips.map { it.y }.average().toFloat()
                hipMin = if (hipMin.isNaN()) y else minOf(hipMin, y); hipMax = if (hipMax.isNaN()) y else maxOf(hipMax, y)
            }
        }
        tick(nowMs, measure = {
            // Out of view for over 3 seconds: paused, not dancing.
            if (nowMs - lastSeenMs > 3000 || torsoN == 0) null else {
                val t = torsoSum / torsoN
                var limbs = 0.0
                for (i in 0 until 6) if (have[i]) { val dx = (maxX[i] - minX[i]).toDouble(); val dy = (maxY[i] - minY[i]).toDouble(); limbs += sqrt(dx * dx + dy * dy) }
                val legs = (0 until 6).filter { it >= 2 && have[it] }.sumOf { i -> val dx = (maxX[i] - minX[i]).toDouble(); val dy = (maxY[i] - minY[i]).toDouble(); sqrt(dx * dx + dy * dy) }
                doubleArrayOf(limbs / t, legs / t, if (hipMin.isNaN()) 0.0 else (hipMax - hipMin) / t)
            }
        }, classify = { cameraLevel(avg(0), avg(1), avg(2)) })
    }

    /**
     * [limbs]: hands, knees and feet movement per second; [legs]: knees and feet only; [bounce]: hips up and down per
     * second. All in torso lengths, averaged over 5 seconds.
     */
    internal fun cameraLevel(limbs: Double, legs: Double, bounce: Double) = when {
        limbs < 0.5 && bounce < 0.04 -> Level.STILL
        // Vigorous needs the whole body working: real bouncing or jumping plus big leg movement.
        bounce >= 0.28 && legs >= 1.6 && limbs >= 3.0 -> Level.VIGOROUS
        // Moderate: you're stepping or bouncing with it, not just moving your arms.
        bounce >= 0.08 && legs >= 0.7 && limbs >= 1.4 -> Level.MODERATE
        else -> Level.LIGHT
    }

    // ---------------- phone motion sensor ----------------
    private val G = 9.80665
    /** One accelerometer reading (m/s²). ENMO: how far the total acceleration goes above gravity (never below 0). */
    fun feedAccel(x: Float, y: Float, z: Float, nowMs: Long) {
        accelSum += maxOf(0.0, sqrt((x * x + y * y + z * z).toDouble()) - G); accelN++
        tick(nowMs, measure = { if (accelN == 0) null else doubleArrayOf(accelSum / accelN / G * 1000.0) }, classify = { accelLevel(avg(0)) })
    }
    /** [enmoMg]: average ENMO in milli-g over the last 5 seconds. Hip cut-points (Hildebrand 2014). */
    internal fun accelLevel(enmoMg: Double) = when {
        enmoMg < 25 -> Level.STILL
        enmoMg < 69 -> Level.LIGHT
        enmoMg < 259 -> Level.MODERATE
        else -> Level.VIGOROUS
    }
}
