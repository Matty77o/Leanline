package uk.matty77o.leanline.lock

import kotlin.math.sqrt

/**
 * Times a dance session from movement, either the camera's view of your body or the phone's motion sensor (phone in a
 * pocket). Each second is still, light, moderate or vigorous; only moving seconds count as dancing. Calories use
 * Compendium of Physical Activities values (light ≈ 3.0 MET, moderate ≈ 5.0, vigorous ≈ 7.3), above resting, like
 * Leanline's other workouts.
 */
class DanceTracker {
    enum class Level(val label: String, val met: Double) { STILL("Still", 1.0), LIGHT("Light", 3.0), MODERATE("Moderate", 5.0), VIGOROUS("Vigorous", 7.3) }

    val seconds = LongArray(Level.entries.size)
    var current = Level.STILL; private set
    private var secondStart = -1L
    private var motion = 0.0
    private var samples = 0
    private var lastBody: Body? = null
    private var lastSeenMs = 0L

    val danceSeconds get() = seconds[1] + seconds[2] + seconds[3]
    fun kcal(kg: Double) = Level.entries.sumOf { (it.met - 1.0) * kg * seconds[it.ordinal] / 3600.0 }
    /** The level you spent longest at (for the diary's intensity). */
    fun main(): Level = listOf(Level.LIGHT, Level.MODERATE, Level.VIGOROUS).maxByOrNull { seconds[it.ordinal] } ?: Level.LIGHT

    private fun tick(nowMs: Long, level: () -> Level) {
        if (secondStart < 0) secondStart = nowMs
        while (nowMs - secondStart >= 1000) {
            current = level(); seconds[current.ordinal]++
            secondStart += 1000; motion = 0.0; samples = 0
        }
    }

    // ---- camera ----
    private fun d(a: Pt?, b: Pt?): Double = if (a == null || b == null || a.seen < 0.5f || b.seen < 0.5f) 0.0
        else sqrt(((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)).toDouble())

    // How far each body point travels within the current second (its spread), so camera jitter barely registers
    // but real dancing (arms and legs swinging) does. Hips count double: moving your whole body matters most.
    private val minX = FloatArray(8) { Float.NaN }; private val maxX = FloatArray(8) { Float.NaN }
    private val minY = FloatArray(8) { Float.NaN }; private val maxY = FloatArray(8) { Float.NaN }
    private var torsoSum = 0.0; private var torsoN = 0

    private fun resetSpread() { for (i in 0 until 8) { minX[i] = Float.NaN; maxX[i] = Float.NaN; minY[i] = Float.NaN; maxY[i] = Float.NaN }; torsoSum = 0.0; torsoN = 0 }
    private fun spread(): Double {
        val t = if (torsoN > 0) torsoSum / torsoN else return 0.0
        var sum = 0.0
        for (i in 0 until 8) if (!minX[i].isNaN()) {
            val dx = (maxX[i] - minX[i]).toDouble(); val dy = (maxY[i] - minY[i]).toDouble()
            sum += sqrt(dx * dx + dy * dy) * (if (i >= 6) 2 else 1)
        }
        return sum / t
    }

    /** One camera frame. Movement is measured relative to your size, so distance from the camera doesn't matter. */
    fun feed(b: Body, nowMs: Long) {
        val torso = listOf(d(b.lShoulder, b.lHip), d(b.rShoulder, b.rHip)).filter { it > 0 }.average().takeIf { !it.isNaN() && it > 1 }
        if (torso != null) {
            lastSeenMs = nowMs; torsoSum += torso; torsoN++; samples++
            listOf(b.lWrist, b.rWrist, b.lKnee, b.rKnee, b.lAnkle, b.rAnkle, b.lHip, b.rHip).forEachIndexed { i, p ->
                if (p != null && p.seen >= 0.5f) {
                    if (minX[i].isNaN()) { minX[i] = p.x; maxX[i] = p.x; minY[i] = p.y; maxY[i] = p.y }
                    else { minX[i] = minOf(minX[i], p.x); maxX[i] = maxOf(maxX[i], p.x); minY[i] = minOf(minY[i], p.y); maxY[i] = maxOf(maxY[i], p.y) }
                }
            }
        }
        val start = secondStart
        tick(nowMs) {
            // Out of view for over 3 seconds: not counted as dancing.
            if (nowMs - lastSeenMs > 3000 || samples == 0) Level.STILL else cameraLevel(spread())
        }
        if (secondStart != start) resetSpread()
    }
    /** Summed spread of hands, knees, feet and hips in one second, in torso lengths. */
    internal fun cameraLevel(spread: Double) = when {
        spread < 0.6 -> Level.STILL
        spread < 1.8 -> Level.LIGHT
        spread < 4.0 -> Level.MODERATE
        else -> Level.VIGOROUS
    }

    // ---- phone motion sensor ----
    private var gravity = 9.81
    /** One accelerometer reading (m/s²). Gravity is filtered out, leaving how much the phone is being moved. */
    fun feedAccel(x: Float, y: Float, z: Float, nowMs: Long) {
        val mag = sqrt((x * x + y * y + z * z).toDouble())
        gravity = gravity * 0.9 + mag * 0.1
        motion += kotlin.math.abs(mag - gravity); samples++
        tick(nowMs) { if (samples == 0) Level.STILL else accelLevel(motion / samples) }
    }
    internal fun accelLevel(avg: Double) = when {
        avg < 0.6 -> Level.STILL
        avg < 2.0 -> Level.LIGHT
        avg < 4.5 -> Level.MODERATE
        else -> Level.VIGOROUS
    }
}
