package uk.matty77o.leanline.lock

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/** A body point from the camera's pose detector, in image pixels (y grows downwards). */
data class Pt(val x: Float, val y: Float, val seen: Float = 1f)

/** The landmarks the counters need. Null when the detector can't see that part of you. */
data class Body(
    val lShoulder: Pt?, val rShoulder: Pt?, val lHip: Pt?, val rHip: Pt?,
    val lKnee: Pt?, val rKnee: Pt?, val lAnkle: Pt?, val rAnkle: Pt?,
    val lWrist: Pt?, val rWrist: Pt?
)

enum class Move(val label: String, val how: String, val met: Double, val repSeconds: Double) {
    JUMPING_JACKS("jumping jacks", "Arms up over your head and feet apart, then back together. That's one.", 8.0, 1.2),
    HIGH_KNEES("high knees", "Bring each knee up to hip height. Every knee counts.", 8.0, 0.6),
    SQUATS("squats", "Bend your knees until your thighs are near level, then stand up straight.", 5.0, 2.5),
    BURPEES("burpees", "Down to the floor, chest low, then jump back up to standing. Side-on to the camera works best.", 8.0, 4.0);

    /** Calories above resting for one rep at this weight. */
    fun kcalPerRep(kg: Double) = (met - 1.0) * kg * (repSeconds / 3600.0)

    /** Enough reps to burn at least [minKcal] (default 10) at your weight, plus up to 20% on top so it isn't always the same. */
    fun reps(rnd: kotlin.random.Random, kg: Double, minKcal: Double = 10.0): Int {
        val base = kotlin.math.ceil(minKcal / kcalPerRep(kg.coerceIn(40.0, 250.0))).toInt()
        val n = base + rnd.nextInt(0, (base / 5) + 1)
        return if (this == HIGH_KNEES && n % 2 == 1) n + 1 else n
    }
}

/**
 * Counts reps from a stream of body poses. Each counter waits for a clear "start" position, then a clear
 * "end" position, so jiggling about or walking past the camera doesn't count.
 */
class RepCounter(val move: Move) {
    var reps = 0
        private set
    private var phaseOpen = false
    private var leftUp = false
    private var rightUp = false
    /** Last feedback for the screen ("Step back, I can't see your feet"). */
    var hint: String? = null
        private set

    private fun ok(p: Pt?) = p != null && p.seen >= 0.5f
    private fun dist(a: Pt, b: Pt) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

    private fun angle(a: Pt, b: Pt, c: Pt): Double {
        val v1x = a.x - b.x; val v1y = a.y - b.y; val v2x = c.x - b.x; val v2y = c.y - b.y
        val d = sqrt((v1x * v1x + v1y * v1y).toDouble()) * sqrt((v2x * v2x + v2y * v2y).toDouble())
        if (d == 0.0) return 180.0
        return Math.toDegrees(acos(((v1x * v2x + v1y * v2y) / d).coerceIn(-1.0, 1.0)))
    }

    /** Feed one camera frame's pose. Returns true when a rep was just completed. */
    fun feed(b: Body): Boolean {
        val shoulders = ok(b.lShoulder) && ok(b.rShoulder)
        val hips = ok(b.lHip) && ok(b.rHip)
        if (!shoulders || !hips) { hint = "Step back so I can see you, head to hips at least."; return false }
        val sw = dist(b.lShoulder!!, b.rShoulder!!).coerceAtLeast(1f)
        val shoulderY = (b.lShoulder.y + b.rShoulder.y) / 2
        val hipY = (b.lHip!!.y + b.rHip!!.y) / 2
        val torso = abs(hipY - shoulderY).coerceAtLeast(1f)
        val before = reps
        when (move) {
            Move.JUMPING_JACKS -> {
                if (!ok(b.lAnkle) || !ok(b.rAnkle) || !ok(b.lWrist) || !ok(b.rWrist)) { hint = "Prop the phone up and step back. I need to see all of you, feet included."; return false }
                val feet = abs(b.lAnkle!!.x - b.rAnkle!!.x)
                val armsUp = b.lWrist!!.y < shoulderY && b.rWrist!!.y < shoulderY
                val armsDown = b.lWrist.y > shoulderY + torso * 0.3f && b.rWrist!!.y > shoulderY + torso * 0.3f
                if (!phaseOpen && armsUp && feet > sw * 1.5f) phaseOpen = true
                else if (phaseOpen && armsDown && feet < sw * 1.25f) { phaseOpen = false; reps++ }
            }
            Move.HIGH_KNEES -> {
                if (!ok(b.lKnee) || !ok(b.rKnee)) { hint = "Step back so I can see your knees."; return false }
                val upLine = hipY + torso * 0.2f
                val downLine = hipY + torso * 0.5f
                if (!leftUp && b.lKnee!!.y < upLine) { leftUp = true; reps++ } else if (leftUp && b.lKnee!!.y > downLine) leftUp = false
                if (!rightUp && b.rKnee!!.y < upLine) { rightUp = true; reps++ } else if (rightUp && b.rKnee!!.y > downLine) rightUp = false
            }
            Move.SQUATS -> {
                val left = ok(b.lKnee) && ok(b.lAnkle); val right = ok(b.rKnee) && ok(b.rAnkle)
                if (!left && !right) { hint = "Step back so I can see your legs, feet included."; return false }
                val a = if (left) angle(b.lHip, b.lKnee!!, b.lAnkle!!) else angle(b.rHip, b.rKnee!!, b.rAnkle!!)
                if (!phaseOpen && a < 110) phaseOpen = true
                else if (phaseOpen && a > 155) { phaseOpen = false; reps++ }
            }
            Move.BURPEES -> {
                // Floor: body roughly horizontal (shoulders level with hips). Up: standing tall again.
                val dx = abs((b.lShoulder.x + b.rShoulder.x) / 2 - (b.lHip.x + b.rHip.x) / 2)
                val dy = abs(hipY - shoulderY)
                val lying = dy < dx * 0.8f
                val standing = dy > dx * 2.5f
                if (!phaseOpen && lying) phaseOpen = true
                else if (phaseOpen && standing) { phaseOpen = false; reps++ }
            }
        }
        hint = null
        return reps > before
    }

    companion object {
        /** Calories above resting for the time it took: (MET − 1) × kg × hours. Honest about how small it is. */
        fun kcal(move: Move, seconds: Double, kg: Double): Double = (move.met - 1.0) * kg * (seconds / 3600.0)
    }
}
