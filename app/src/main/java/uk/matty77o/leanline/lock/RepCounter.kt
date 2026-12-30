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
    val lWrist: Pt?, val rWrist: Pt?,
    val lElbow: Pt? = null, val rElbow: Pt? = null
)

enum class Move(val label: String, val how: String, val met: Double, val repSeconds: Double, val paired: Boolean = false, val gentle: Boolean = false) {
    JUMPING_JACKS("jumping jacks", "Arms up over your head and feet apart, then back together. That's one.", 8.0, 1.2),
    HIGH_KNEES("high knees", "Bring each knee up to hip height. Every knee counts.", 8.0, 0.6, true),
    SQUATS("squats", "Bend your knees until your thighs are near level, then stand up straight.", 5.0, 2.5),
    BURPEES("burpees", "Start standing. Squat, hands to the floor, kick back, then jump back up. Facing the camera is fine.", 8.0, 4.0),
    TUCK_JUMP_BURPEES("tuck jump burpees", "Start standing. Squat, hands to the floor, kick back, come back in, then jump and tuck your knees up high.", 8.0, 5.0),
    LUNGES("lunges", "Step forward and drop your back knee towards the floor, then stand up. Swap legs. Each one counts.", 4.0, 2.0, true),
    BUTT_KICKS("butt kicks", "Jog on the spot, kicking each heel up towards your bum. Every kick counts.", 8.0, 0.5, true),
    SKY_PUNCHES("sky punches", "Punch straight up above your head, one arm then the other. Every punch counts.", 5.0, 0.5, true),
    TOE_TOUCHES("toe touches", "Feet wider than your hips. Reach one hand down towards the opposite foot, then stand tall. Swap sides. Each touch counts.", 4.0, 1.5, true),
    SKATERS("skaters", "Leap sideways from one foot to the other, like a speed skater. Every leap counts.", 7.0, 1.0, true),
    SIDE_LUNGES("side lunges", "Feet wide. Bend one knee and sit your hips back over it, other leg straight, then push back up. Swap sides. Each one counts.", 4.5, 2.4, true),
    SQUAT_JUMPS("squat jumps", "Squat down, then spring up off the floor and land softly back into the next squat. ${uk.matty77o.leanline.lemy.LemyName.value} counts each squat.", 8.0, 2.8),
    // Gentle, low-impact moves (C-section recovery): no jumping, no twisting, nothing overhead or stretching the tummy.
    MARCHING("marching on the spot", "March on the spot, lifting each knee a little. No jumping. Every step counts.", 3.5, 0.6, true, gentle = true),
    MINI_SQUATS("mini squats", "Feet hip-width apart, bend your knees a little as if starting to sit in a chair, then stand. Hold a chair if you like.", 3.5, 3.0, gentle = true),
    SIDE_STEPS("side steps", "Step to one side, bring the other foot to meet it, then step back the other way. Every step counts.", 3.5, 1.2, true, gentle = true),
    ARM_RAISES("front arm raises", "Lift both arms out in front of you to shoulder height, then lower them slowly. Not above your head.", 2.8, 2.0, gentle = true),
    SIDE_ARM_RAISES("side arm raises", "Lift both arms out to the sides to shoulder height, like a T, then lower them slowly. Not above your head.", 2.8, 2.0, gentle = true);

    /** Calories above resting for one rep at this weight. */
    fun kcalPerRep(kg: Double) = (met - 1.0) * kg * (repSeconds / 3600.0)

    /** Enough reps to burn at least [minKcal] (default 10) at your weight, plus up to 20% on top so it isn't always the same. */
    fun reps(rnd: kotlin.random.Random, kg: Double, minKcal: Double = 10.0): Int {
        val base = kotlin.math.ceil(minKcal / kcalPerRep(kg.coerceIn(40.0, 250.0))).toInt()
        val n = base + rnd.nextInt(0, (base / 5) + 1)
        return if (paired && n % 2 == 1) n + 1 else n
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
    /** What to do next ("Now jump up"), so you can see Lemy is following you. */
    var next: String? = null
        private set
    // Burpees/squats: where your shoulders sit when you're standing, and your standing torso size.
    private var standShoulderY: Float? = null
    // Where your feet are when you stand: a jump has to actually lift them off the floor.
    private var standAnkleY: Float? = null
    private var standHipY: Float? = null
    private var tuckFrames = 0
    private var tuckDone = false
    private val burpee get() = move == Move.BURPEES || move == Move.TUCK_JUMP_BURPEES
    private var skateBase: Float? = null
    private var skateSide = 0
    private var standTorso = 0f
    private var lastShoulderY: Float? = null
    // Butt kicks: each leg's thigh length on screen (hip to knee, the longest seen).
    private val bkShin = floatArrayOf(0f, 0f)

    private fun ok(p: Pt?) = p != null && p.seen >= 0.7f

    // ---- debouncing: a position only counts once it has been held for several frames in a row ----
    private val streaks = HashMap<String, Int>()
    private fun held(key: String, cond: Boolean, frames: Int = HOLD): Boolean {
        val n = if (cond) (streaks[key] ?: 0) + 1 else 0
        streaks[key] = n
        return n >= frames
    }
    private var frame = 0L
    private var lastRepFrame = -1000L
    /** Count a rep only if it isn't impossibly soon after the last one. */
    private fun rep(minFrames: Int): Boolean {
        if (frame - lastRepFrame < minFrames) return false
        lastRepFrame = frame; reps++; return true
    }
    // Squats: standing hip height and thigh length, learned while you stand.
    private var standHipY: Float? = null
    private var thigh = 0f
    private fun dist(a: Pt, b: Pt) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

    private fun angle(a: Pt, b: Pt, c: Pt): Double {
        val v1x = a.x - b.x; val v1y = a.y - b.y; val v2x = c.x - b.x; val v2y = c.y - b.y
        val d = sqrt((v1x * v1x + v1y * v1y).toDouble()) * sqrt((v2x * v2x + v2y * v2y).toDouble())
        if (d == 0.0) return 180.0
        return Math.toDegrees(acos(((v1x * v2x + v1y * v2y) / d).coerceIn(-1.0, 1.0)))
    }

    /** Feed one camera frame's pose. Returns true when a rep was just completed. */
    fun feed(b: Body): Boolean {
        frame++
        val shoulders = ok(b.lShoulder) && ok(b.rShoulder)
        val hips = ok(b.lHip) && ok(b.rHip)
        if (!shoulders || !hips) {
            // Dropping to the floor often takes you out of view: if you were on the way down, that counts as down.
            val sy = standShoulderY; val ly = lastShoulderY
            // (Only when you were already well on the way down and stay out of view for a moment, not a quick duck.)
            if (burpee && !phaseOpen && sy != null && ly != null && ly > sy + standTorso * 0.45f && held("bp-gone", true, 4)) {
                phaseOpen = true; next = "Now jump back up"; hint = null; return false
            }
            if (!(burpee && phaseOpen)) hint = "Step back so I can see you, head to hips at least."
            return false
        }
        held("bp-gone", false)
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
                val open = held("jj-open", armsUp && feet > sw * 1.5f)
                val closed = held("jj-closed", armsDown && feet < sw * 1.25f)
                if (!phaseOpen && open) phaseOpen = true
                else if (phaseOpen && closed) { phaseOpen = false; rep(MIN_FRAMES_FAST) }
                next = if (phaseOpen) "Now back together" else "Arms up, feet apart"
            }
            Move.HIGH_KNEES -> {
                if (!ok(b.lKnee) || !ok(b.rKnee)) { hint = "Step back so I can see your knees."; return false }
                val upLine = hipY + torso * 0.2f
                val downLine = hipY + torso * 0.5f
                val lUp = held("hk-lu", b.lKnee!!.y < upLine, 2); val lDown = held("hk-ld", b.lKnee.y > downLine, 2)
                val rUp = held("hk-ru", b.rKnee!!.y < upLine, 2); val rDown = held("hk-rd", b.rKnee.y > downLine, 2)
                if (!leftUp && lUp) { leftUp = true; reps++ } else if (leftUp && lDown) leftUp = false
                if (!rightUp && rUp) { rightUp = true; reps++ } else if (rightUp && rDown) rightUp = false
                next = "Knees up to hip height!"
            }
            Move.SIDE_LUNGES -> {
                val left = ok(b.lKnee) && ok(b.lAnkle); val right = ok(b.rKnee) && ok(b.rAnkle)
                if (!left || !right) { hint = "Step back so I can see both legs, feet included."; return false }
                val la = angle(b.lHip, b.lKnee!!, b.lAnkle!!); val ra = angle(b.rHip, b.rKnee!!, b.rAnkle!!)
                val kneeY = (b.lKnee.y + b.rKnee.y) / 2
                if (la > 160 && ra > 160) {
                    thigh = maxOf(thigh * 0.98f, abs(kneeY - hipY))
                    val sh = standHipY
                    standHipY = if (sh == null) hipY else sh * 0.9f + hipY * 0.1f
                }
                val drop = hipY - (standHipY ?: hipY)
                val wide = abs(b.lAnkle.x - b.rAnkle.x) > sw * 1.6f
                // Feet wide, one knee bent and the other straight, hips down.
                val down = held("sl-down", wide && minOf(la, ra) < 130 && maxOf(la, ra) > 150 && thigh > 0f && drop > thigh * 0.2f)
                val up = held("sl-up", la > 155 && ra > 155 && drop < thigh * 0.1f)
                if (!phaseOpen && down) phaseOpen = true
                else if (phaseOpen && up) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Push back up to the middle" else "Sit back over one knee"
            }
            Move.SIDE_ARM_RAISES -> {
                if (!ok(b.lWrist) || !ok(b.rWrist)) { hint = "Step back so I can see your hands."; return false }
                val cx = (b.lShoulder.x + b.rShoulder.x) / 2
                val wideArms = abs(b.lWrist!!.x - cx) > sw * 1.1f && abs(b.rWrist!!.x - cx) > sw * 1.1f
                val up = held("sa-up", wideArms && b.lWrist.y < shoulderY + torso * 0.25f && b.rWrist.y < shoulderY + torso * 0.25f)
                val down = held("sa-down", b.lWrist.y > shoulderY + torso * 0.7f && b.rWrist!!.y > shoulderY + torso * 0.7f)
                if (!phaseOpen && up) phaseOpen = true
                else if (phaseOpen && down) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Lower them slowly" else "Arms out to a T"
            }
            Move.SQUATS, Move.SQUAT_JUMPS -> {
                val left = ok(b.lKnee) && ok(b.lAnkle); val right = ok(b.rKnee) && ok(b.rAnkle)
                if (!left || !right) { hint = "Step back so I can see both legs, feet included."; return false }
                // Both knees must bend, and the hips must really drop below standing height.
                val la = angle(b.lHip, b.lKnee!!, b.lAnkle!!); val ra = angle(b.rHip, b.rKnee!!, b.rAnkle!!)
                val kneeY = (b.lKnee.y + b.rKnee.y) / 2
                if (la > 160 && ra > 160) {
                    thigh = maxOf(thigh * 0.98f, abs(kneeY - hipY))
                    val sh = standHipY
                    standHipY = if (sh == null) hipY else sh * 0.9f + hipY * 0.1f
                }
                val baseHip = standHipY ?: hipY
                val drop = hipY - baseHip
                val down = held("sq-down", la < 115 && ra < 115 && thigh > 0f && drop > thigh * 0.35f)
                val up = held("sq-up", la > 155 && ra > 155 && drop < thigh * 0.15f)
                if (!phaseOpen && down) phaseOpen = true
                else if (phaseOpen && up) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Now stand up" else "Squat down"
            }
            Move.LUNGES -> {
                val left = ok(b.lKnee) && ok(b.lAnkle); val right = ok(b.rKnee) && ok(b.rAnkle)
                if (!left || !right) { hint = "Step back so I can see both legs, feet included."; return false }
                val la = angle(b.lHip, b.lKnee!!, b.lAnkle!!); val ra = angle(b.rHip, b.rKnee!!, b.rAnkle!!)
                val kneeY = (b.lKnee.y + b.rKnee.y) / 2
                if (la > 160 && ra > 160) {
                    thigh = maxOf(thigh * 0.98f, abs(kneeY - hipY))
                    val sh = standHipY
                    standHipY = if (sh == null) hipY else sh * 0.9f + hipY * 0.1f
                }
                val drop = hipY - (standHipY ?: hipY)
                // One knee bends much more than the other (unlike a squat), and the hips really go down.
                val down = held("lg-down", minOf(la, ra) < 120 && abs(la - ra) > 20 && thigh > 0f && drop > thigh * 0.3f)
                val up = held("lg-up", la > 155 && ra > 155 && drop < thigh * 0.15f)
                if (!phaseOpen && down) phaseOpen = true
                else if (phaseOpen && up) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Now push back up" else "Step and drop"
            }
            Move.BUTT_KICKS -> {
                // Works facing the camera or side-on, one leg at a time. A heel flicked behind you is often hard for the
                // camera to see, so a less certain ankle still counts here, and one leg out of view doesn't stop the other.
                fun seen(p: Pt?) = p != null && p.seen >= 0.3f
                val lOk = seen(b.lKnee) && seen(b.lAnkle); val rOk = seen(b.rKnee) && seen(b.rAnkle)
                if (!lOk && !rOk) { hint = "Step back so I can see your legs, feet included."; return false }
                // Each thigh's length (hip to knee, the longest seen) is the ruler: standing, the foot sits about a thigh's
                // length below the knee; kicked, it comes right up. The knee has to stay down, so high knees don't count.
                fun learn(h: Pt, k: Pt, i: Int) { bkShin[i] = maxOf(bkShin[i] * 0.998f, dist(h, k)) }
                fun kicked(h: Pt, k: Pt, a: Pt, i: Int) = bkShin[i] > 0f && (a.y - k.y) < bkShin[i] * 0.55f && (k.y - h.y) > bkShin[i] * 0.6f
                fun down(k: Pt, a: Pt, i: Int) = bkShin[i] > 0f && (a.y - k.y) > bkShin[i] * 0.75f
                if (lOk) learn(b.lHip, b.lKnee!!, 0)
                if (rOk) learn(b.rHip, b.rKnee!!, 1)
                val lUp = held("bk-lu", lOk && kicked(b.lHip, b.lKnee!!, b.lAnkle!!, 0), 1); val lDown = held("bk-ld", lOk && down(b.lKnee!!, b.lAnkle!!, 0), 2)
                val rUp = held("bk-ru", rOk && kicked(b.rHip, b.rKnee!!, b.rAnkle!!, 1), 1); val rDown = held("bk-rd", rOk && down(b.rKnee!!, b.rAnkle!!, 1), 2)
                if (!leftUp && lUp) { leftUp = true; reps++ } else if (leftUp && lDown) leftUp = false
                if (!rightUp && rUp) { rightUp = true; reps++ } else if (rightUp && rDown) rightUp = false
                next = "Heels to your bum!"
            }
            Move.SKY_PUNCHES -> {
                if (!ok(b.lWrist) || !ok(b.rWrist)) { hint = "Step back so I can see your hands above your head."; return false }
                // A real sky punch: the arm goes straight up above the head, more or less over its own shoulder, with the
                // elbow lifted above the shoulder and the arm nearly straight. Waving or wiggling your arms in front of you,
                // or a half punch at face height, doesn't count. Back down means the fist returns to the chest.
                fun punched(w: Pt, e: Pt?, sh: Pt): Boolean {
                    val high = w.y < shoulderY - torso * 0.75f && abs(w.x - sh.x) < sw * 1.2f
                    if (e == null || e.seen < 0.5f) return high
                    return high && e.y < shoulderY - torso * 0.25f && angle(sh, e, w) > 145.0
                }
                fun lowered(w: Pt, e: Pt?) = w.y > shoulderY - torso * 0.1f && (e == null || e.seen < 0.5f || e.y > shoulderY - torso * 0.05f)
                val lUp = held("sp-lu", punched(b.lWrist!!, b.lElbow, b.lShoulder!!), 2); val lDown = held("sp-ld", lowered(b.lWrist, b.lElbow), 2)
                val rUp = held("sp-ru", punched(b.rWrist!!, b.rElbow, b.rShoulder!!), 2); val rDown = held("sp-rd", lowered(b.rWrist, b.rElbow), 2)
                if (!leftUp && lUp) { leftUp = true; reps++ } else if (leftUp && lDown) leftUp = false
                if (!rightUp && rUp) { rightUp = true; reps++ } else if (rightUp && rDown) rightUp = false
                next = "Punch the sky, then back to your chest"
            }
            Move.TOE_TOUCHES -> {
                if (!ok(b.lKnee) || !ok(b.rKnee) || !ok(b.lWrist) || !ok(b.rWrist)) { hint = "Step back so I can see your hands and knees."; return false }
                // A hand reaches down past knee height, on the other side of the body (towards the opposite foot).
                val kneeY = (b.lKnee!!.y + b.rKnee!!.y) / 2
                val cx = (b.lHip.x + b.rHip.x) / 2
                fun reached(w: Pt, ownHip: Pt) = w.y > kneeY && abs(w.x - ownHip.x) > abs(w.x - (2 * cx - ownHip.x)) * 0.8f
                val lHit = held("tt-l", reached(b.rWrist!!, b.rHip))
                val rHit = held("tt-r", reached(b.lWrist!!, b.lHip))
                val tall = held("tt-up", b.lWrist.y < hipY && b.rWrist.y < hipY)
                if (!phaseOpen && (lHit || rHit)) phaseOpen = true
                else if (phaseOpen && tall) { phaseOpen = false; rep(MIN_FRAMES_FAST) }
                next = if (phaseOpen) "Stand tall, swap sides" else "Reach to the opposite foot"
            }
            Move.SKATERS -> {
                val cx = (b.lHip.x + b.rHip.x) / 2
                // Follow where you stand on average, then count each leap well out to one side or the other.
                val base = skateBase?.let { it * 0.97f + cx * 0.03f } ?: cx
                skateBase = base
                val right = held("sk-r", cx > base + sw * 0.6f, 2); val left = held("sk-l", cx < base - sw * 0.6f, 2)
                if (right && skateSide != 1) { skateSide = 1; rep(MIN_FRAMES_FAST) }
                else if (left && skateSide != -1) { skateSide = -1; rep(MIN_FRAMES_FAST) }
                next = if (skateSide == 1) "Now leap the other way" else "Leap to the side"
            }
            Move.MARCHING -> {
                if (!ok(b.lKnee) || !ok(b.rKnee)) { hint = "Step back so I can see your knees."; return false }
                // A small knee lift: one knee clearly higher than the other, then level again.
                val lUp = held("mc-lu", b.lKnee!!.y < b.rKnee!!.y - torso * 0.18f, 2); val rUp = held("mc-ru", b.rKnee.y < b.lKnee.y - torso * 0.18f, 2)
                val level = held("mc-lv", abs(b.lKnee.y - b.rKnee.y) < torso * 0.05f, 2)
                if (!leftUp && lUp) { leftUp = true; reps++ } else if (leftUp && (level || rUp)) leftUp = false
                if (!rightUp && rUp) { rightUp = true; reps++ } else if (rightUp && (level || lUp)) rightUp = false
                next = "Lift one knee, then the other"
            }
            Move.MINI_SQUATS -> {
                val left = ok(b.lKnee) && ok(b.lAnkle); val right = ok(b.rKnee) && ok(b.rAnkle)
                if (!left || !right) { hint = "Step back so I can see both legs, feet included."; return false }
                val la = angle(b.lHip, b.lKnee!!, b.lAnkle!!); val ra = angle(b.rHip, b.rKnee!!, b.rAnkle!!)
                val kneeY = (b.lKnee.y + b.rKnee.y) / 2
                if (la > 160 && ra > 160) {
                    thigh = maxOf(thigh * 0.98f, abs(kneeY - hipY))
                    val sh = standHipY
                    standHipY = if (sh == null) hipY else sh * 0.9f + hipY * 0.1f
                }
                val drop = hipY - (standHipY ?: hipY)
                // Only a small bend is needed.
                val down = held("ms-down", la < 150 && ra < 150 && thigh > 0f && drop > thigh * 0.15f)
                val up = held("ms-up", la > 160 && ra > 160 && drop < thigh * 0.06f)
                if (!phaseOpen && down) phaseOpen = true
                else if (phaseOpen && up) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Now stand tall" else "Bend your knees a little"
            }
            Move.SIDE_STEPS -> {
                if (!ok(b.lAnkle) || !ok(b.rAnkle)) { hint = "Step back so I can see your feet."; return false }
                val feet = abs(b.lAnkle!!.x - b.rAnkle!!.x)
                val apart = held("ss-apart", feet > sw * 1.5f, 2); val together = held("ss-tog", feet < sw * 1.0f, 2)
                if (!phaseOpen && apart) phaseOpen = true
                else if (phaseOpen && together) { phaseOpen = false; rep(MIN_FRAMES_FAST) }
                next = if (phaseOpen) "Bring your feet together" else "Step out to the side"
            }
            Move.ARM_RAISES -> {
                if (!ok(b.lWrist) || !ok(b.rWrist)) { hint = "Step back so I can see your hands."; return false }
                // Up to about shoulder height (not overhead), then back down by your sides.
                val up = held("ar-up", b.lWrist!!.y < shoulderY + torso * 0.2f && b.rWrist!!.y < shoulderY + torso * 0.2f)
                val down = held("ar-down", b.lWrist.y > shoulderY + torso * 0.7f && b.rWrist!!.y > shoulderY + torso * 0.7f)
                if (!phaseOpen && up) phaseOpen = true
                else if (phaseOpen && down) { phaseOpen = false; rep(MIN_FRAMES_SLOW) }
                next = if (phaseOpen) "Lower them slowly" else "Arms up to shoulder height"
            }
            Move.BURPEES, Move.TUCK_JUMP_BURPEES -> {
                // Works facing the camera or side-on. Down: shoulders drop well below standing height (or the body
                // goes flat). Up: shoulders back near standing height with the body upright.
                val dx = abs((b.lShoulder.x + b.rShoulder.x) / 2 - (b.lHip.x + b.rHip.x) / 2)
                val upright = torso > dx * 1.5f
                val kneesLow = !ok(b.lKnee) || !ok(b.rKnee) || (b.lKnee!!.y > hipY + torso * 0.5f && b.rKnee!!.y > hipY + torso * 0.5f)
                val anklesSeen = ok(b.lAnkle) && ok(b.rAnkle)
                val ankleY = if (anklesSeen) (b.lAnkle!!.y + b.rAnkle!!.y) / 2 else null
                if (upright && kneesLow && (standTorso == 0f || torso > standTorso * 0.85f)) {
                    standTorso = maxOf(standTorso * 0.98f, torso)
                    val sy = standShoulderY
                    // Only learn "standing" from standing up tall, so half squats can't slowly drag it down.
                    standShoulderY = if (sy == null) shoulderY else if (shoulderY < sy + standTorso * 0.08f) sy * 0.9f + shoulderY * 0.1f else sy
                    if (!phaseOpen && shoulderY < (sy ?: shoulderY) + standTorso * 0.08f) standHipY = standHipY?.let { h -> h * 0.9f + hipY * 0.1f } ?: hipY
                    if (ankleY != null && !phaseOpen) standAnkleY = standAnkleY?.let { a -> if (ankleY > a - standTorso * 0.05f) a * 0.9f + ankleY * 0.1f else a } ?: ankleY
                }
                val sy = standShoulderY ?: shoulderY
                val st = if (standTorso > 0f) standTorso else torso
                // Down means the floor part of a burpee: the body lying flat (side-on), or, facing the camera, shoulders right
                // down low with the body pointing at you (plank). A squat keeps you upright, so it never counts as down.
                val down = torso < dx * 0.8f || (shoulderY > sy + st * 1.1f && torso < st * 0.45f)
                val up = upright && shoulderY < sy + st * 0.25f
                val isDown = held("bp-down", down); val isUp = held("bp-up", up)
                // Tuck jump: knees pulled up to about hip height while the hips are still up at standing height. With your
                // feet on the floor that can't happen (in a squat the hips drop down to the knees, and rising from one the
                // knees stay well below the hips), so it means you've left the ground, without needing to see your feet
                // or catch the exact top of the jump. Or, when the feet are in view: feet clearly off the floor with knees up.
                val sh = standHipY
                val knees = listOfNotNull(b.lKnee?.takeIf { ok(it) }, b.rKnee?.takeIf { ok(it) })
                val kneeTop = knees.maxOfOrNull { it.y }
                val hipsUp = sh != null && hipY < sh + st * 0.15f
                val sa = standAnkleY
                val feetUp = ankleY != null && sa != null && ankleY < sa - st * 0.15f
                val tucked = move == Move.TUCK_JUMP_BURPEES && kneeTop != null && (
                    (hipsUp && kneeTop < hipY + torso * 0.2f) || (feetUp && kneeTop < hipY + torso * 0.35f))
                val clearTuck = tucked && hipsUp && kneeTop!! < hipY + torso * 0.1f
                if (phaseOpen && tucked) tuckFrames++
                // A jump is brief: one clear frame, or two looser ones, is enough.
                if (phaseOpen && (clearTuck || tuckFrames >= 2)) tuckDone = true
                if (!phaseOpen && isDown) { phaseOpen = true; tuckDone = false; tuckFrames = 0 }
                else if (phaseOpen && isUp && kneesLow) {
                    if (move == Move.BURPEES || tuckDone) { phaseOpen = false; tuckDone = false; rep(MIN_FRAMES_SLOW) }
                    else next = "Jump and tuck those knees up!"
                }
                if (!(move == Move.TUCK_JUMP_BURPEES && phaseOpen && isUp && !tuckDone))
                    next = if (!phaseOpen) "Squat down, hands to the floor"
                    else if (move == Move.TUCK_JUMP_BURPEES) (if (tuckDone) "Land and stand tall" else "Back up and tuck jump!")
                    else "Now jump back up"
            }
        }
        hint = null
        lastShoulderY = shoulderY
        return reps > before
    }

    companion object {
        /** Frames a position must be held (the camera sends about 15–30 a second). */
        const val HOLD = 3
        const val MIN_FRAMES_FAST = 8    // jumping jacks: no faster than ~3 a second
        const val MIN_FRAMES_SLOW = 12   // squats and burpees
        /** Calories above resting for the time it took: (MET − 1) × kg × hours. Honest about how small it is. */
        fun kcal(move: Move, seconds: Double, kg: Double): Double = (move.met - 1.0) * kg * (seconds / 3600.0)
    }
}
