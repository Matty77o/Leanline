package uk.matty77o.leanline.lock

import uk.matty77o.leanline.lock.DanceTracker.Level
import uk.matty77o.leanline.lock.MoveDemos.Pose

/**
 * Follow-along dance routines made of simple dance-fitness steps, each shown by the app's moving figure. No music or
 * choreography from anyone else: put your own music on (or let Spotify carry on). Gentle routines have no jumps.
 */
object DanceRoutines {
    enum class Step(val label: String, val how: String, val level: Level, val beatMs: Float, val noJump: Boolean = true) {
        STEP_TOUCH("Step touch", "Step to the side, bring the other foot in to tap. Clap as your feet meet. Then the other way.", Level.LIGHT, 520f),
        HIP_SWAY("Hip sway", "Feet apart, knees soft. Sway your hips side to side with the beat, arms loose.", Level.LIGHT, 560f),
        MARCH_CLAP("March and clap", "March on the spot, lifting your knees, and clap in front of you.", Level.LIGHT, 480f),
        ARM_WAVES("Arm waves", "Stand tall and sweep your arms up and over to one side, then the other.", Level.LIGHT, 650f),
        GRAPEVINE("Grapevine", "Step to the side, cross the other foot behind, step to the side again, then tap. Back the other way.", Level.MODERATE, 450f),
        DISCO_POINT("Disco point", "Point up and across with one hand, then down to the opposite hip, stepping side to side.", Level.MODERATE, 480f),
        HEEL_DIGS("Heel digs", "Tap one heel out in front, then the other, pushing both arms forward each time. Keep it bouncy.", Level.MODERATE, 430f),
        SALSA_BASIC("Salsa basic", "Rock forward on one foot, back to the middle, then back on the other. Let your hips follow.", Level.MODERATE, 430f),
        BOUNCE_ROLL("Bounce and roll", "Bounce from your knees and roll your arms over each other in front of you.", Level.MODERATE, 400f),
        STAR_JUMPS("Party jumps", "Jump out wide with your arms up, then back in. Step out instead to make it easier.", Level.VIGOROUS, 400f, noJump = false),
        RUN_PUMP("Run and pump", "Jog on the spot, knees up, pumping your arms up to the ceiling.", Level.VIGOROUS, 300f, noJump = false),
        JUMP_TWIST("Jump twist", "Small jumps, twisting your hips one way and your arms the other.", Level.VIGOROUS, 380f, noJump = false);

        fun frames(): List<Pose> = framesOf(this)
    }

    data class Part(val step: Step, val seconds: Int)
    data class Routine(val id: String, val name: String, val about: String, val parts: List<Part>, val gentle: Boolean = false) {
        val seconds get() = parts.sumOf { it.seconds }
        val level: Level get() = Level.entries.maxBy { l -> parts.filter { it.step.level == l }.sumOf { it.seconds } }
        /** Estimated calories if you follow it all (above resting). */
        fun kcal(kg: Double) = kcalUpTo(kg, seconds)
        /** Calories for the first [secs] seconds (if you stop early). */
        fun kcalUpTo(kg: Double, secs: Int): Double { var left = secs; var k = 0.0
            for (p in parts) { val s = minOf(left, p.seconds); k += (p.step.level.met - 1.0) * kg * s / 3600.0; left -= s; if (left <= 0) break }
            return k }
        fun levelUpTo(secs: Int): Level { var left = secs; val t = LongArray(Level.entries.size)
            for (p in parts) { val s = minOf(left, p.seconds); t[p.step.level.ordinal] += s.toLong(); left -= s; if (left <= 0) break }
            return Level.entries.maxBy { t[it.ordinal] } }
    }

    private fun r(vararg p: Pair<Step, Int>) = p.map { Part(it.first, it.second) }
    val ALL = listOf(
        Routine("warmup", "Warm-up groove", "Easy steps to get moving. Good to start with.",
            r(Step.MARCH_CLAP to 45, Step.STEP_TOUCH to 60, Step.HIP_SWAY to 45, Step.ARM_WAVES to 45, Step.STEP_TOUCH to 45, Step.MARCH_CLAP to 60)),
        Routine("gentle", "Gentle sway", "Low impact, no jumping or twisting hard. Fine after a C-section once you're cleared to exercise.",
            r(Step.MARCH_CLAP to 60, Step.HIP_SWAY to 60, Step.STEP_TOUCH to 60, Step.ARM_WAVES to 60, Step.STEP_TOUCH to 60, Step.MARCH_CLAP to 60), gentle = true),
        Routine("disco", "Disco night", "Point, step and grapevine. Steady moderate effort.",
            r(Step.STEP_TOUCH to 60, Step.DISCO_POINT to 60, Step.GRAPEVINE to 60, Step.BOUNCE_ROLL to 45, Step.DISCO_POINT to 60, Step.GRAPEVINE to 60, Step.HEEL_DIGS to 45, Step.HIP_SWAY to 60)),
        Routine("latin", "Latin party", "Salsa steps and hips, with a few livelier bits.",
            r(Step.HIP_SWAY to 60, Step.SALSA_BASIC to 90, Step.STEP_TOUCH to 45, Step.SALSA_BASIC to 90, Step.HEEL_DIGS to 60, Step.SALSA_BASIC to 90, Step.BOUNCE_ROLL to 60, Step.HIP_SWAY to 60)),
        Routine("cardio", "Cardio dance blast", "Bursts of jumping and running between moderate steps. Sweaty.",
            r(Step.MARCH_CLAP to 60, Step.GRAPEVINE to 60, Step.STAR_JUMPS to 40, Step.BOUNCE_ROLL to 60, Step.RUN_PUMP to 40, Step.DISCO_POINT to 60,
                Step.JUMP_TWIST to 40, Step.HEEL_DIGS to 60, Step.STAR_JUMPS to 40, Step.RUN_PUMP to 40, Step.STEP_TOUCH to 60, Step.HIP_SWAY to 60)),
        Routine("quick", "Five-minute boost", "Short and lively for when you've only got a few minutes.",
            r(Step.STEP_TOUCH to 40, Step.GRAPEVINE to 50, Step.BOUNCE_ROLL to 50, Step.STAR_JUMPS to 30, Step.DISCO_POINT to 50, Step.RUN_PUMP to 30, Step.HIP_SWAY to 50))
    )

    // ---------------- figures ----------------
    // Joints: head, neck, pelvis, L elbow, L hand, R elbow, R hand, L knee, L foot, R knee, R foot (100×100, floor at 95).
    private fun body(dx: Float = 0f, dy: Float = 0f, hip: Float = 0f, arms: FloatArray, legs: FloatArray) =
        Pose(50f + dx, 13f + dy, 50f + dx, 24f + dy, 50f + dx + hip, 52f + dy, *arms, *legs)
    private val LEGS = floatArrayOf(46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f)
    private val WIDE = floatArrayOf(42f, 72f, 38f, 94f, 58f, 72f, 62f, 94f)
    private val CLAP = floatArrayOf(42f, 40f, 49f, 32f, 58f, 40f, 51f, 32f)
    private val LOW = floatArrayOf(39f, 38f, 34f, 50f, 61f, 38f, 66f, 50f)
    private val UP = floatArrayOf(40f, 16f, 36f, 4f, 60f, 16f, 64f, 4f)
    private val PUMP = floatArrayOf(42f, 22f, 44f, 8f, 58f, 30f, 60f, 44f)
    private fun shift(a: FloatArray, dx: Float, dy: Float = 0f) = FloatArray(a.size) { if (it % 2 == 0) a[it] + dx else a[it] + dy }

    private fun framesOf(s: Step): List<Pose> = when (s) {
        Step.STEP_TOUCH -> { val a = body(-6f, arms = shift(CLAP, -6f), legs = floatArrayOf(38f, 72f, 36f, 94f, 46f, 73f, 44f, 94f))
            val b = body(-3f, arms = shift(LOW, -3f), legs = floatArrayOf(40f, 72f, 37f, 94f, 52f, 72f, 56f, 94f))
            listOf(b, a, MoveDemos.mirror(b), MoveDemos.mirror(a)) }
        Step.HIP_SWAY -> { val a = body(-2f, hip = -6f, arms = floatArrayOf(38f, 40f, 34f, 54f, 60f, 40f, 62f, 54f), legs = floatArrayOf(40f, 72f, 40f, 94f, 54f, 72f, 60f, 94f))
            listOf(a, MoveDemos.mirror(a)) }
        Step.MARCH_CLAP -> { val a = body(arms = CLAP, legs = floatArrayOf(44f, 62f, 44f, 80f, 54f, 72f, 55f, 94f))
            val b = body(arms = LOW, legs = LEGS)
            listOf(a, b, MoveDemos.mirror(a), b) }
        Step.ARM_WAVES -> { val a = body(arms = floatArrayOf(44f, 14f, 56f, 4f, 62f, 16f, 74f, 8f), legs = WIDE)
            val b = body(arms = UP, legs = WIDE)
            listOf(a, b, MoveDemos.mirror(a), b) }
        Step.GRAPEVINE -> { val out = body(-8f, arms = shift(LOW, -8f), legs = floatArrayOf(36f, 72f, 30f, 94f, 50f, 72f, 50f, 94f))
            val cross = body(-12f, arms = shift(CLAP, -12f), legs = floatArrayOf(36f, 72f, 32f, 94f, 40f, 73f, 28f, 94f))
            val tap = body(-14f, arms = shift(CLAP, -14f), legs = floatArrayOf(32f, 72f, 30f, 94f, 42f, 73f, 40f, 94f))
            listOf(out, cross, out, tap, MoveDemos.mirror(out), MoveDemos.mirror(cross), MoveDemos.mirror(out), MoveDemos.mirror(tap)) }
        Step.DISCO_POINT -> { val up = body(-4f, arms = floatArrayOf(36f, 40f, 40f, 52f, 64f, 18f, 76f, 6f), legs = floatArrayOf(40f, 72f, 38f, 94f, 48f, 73f, 46f, 94f))
            val down = body(-2f, arms = floatArrayOf(36f, 40f, 40f, 52f, 58f, 38f, 44f, 54f), legs = WIDE)
            listOf(up, down, MoveDemos.mirror(up), MoveDemos.mirror(down)) }
        Step.HEEL_DIGS -> { val a = body(dy = 2f, arms = floatArrayOf(40f, 34f, 44f, 30f, 60f, 34f, 56f, 30f), legs = floatArrayOf(44f, 74f, 38f, 92f, 55f, 73f, 56f, 94f))
            val b = body(arms = floatArrayOf(39f, 38f, 36f, 48f, 61f, 38f, 64f, 48f), legs = LEGS)
            listOf(a, b, MoveDemos.mirror(a), b) }
        Step.SALSA_BASIC -> { val a = body(-3f, hip = -5f, arms = floatArrayOf(40f, 38f, 46f, 34f, 62f, 36f, 58f, 30f), legs = floatArrayOf(44f, 72f, 42f, 92f, 56f, 72f, 58f, 94f))
            val mid = body(arms = floatArrayOf(40f, 38f, 46f, 34f, 62f, 36f, 58f, 30f), legs = LEGS)
            listOf(a, mid, MoveDemos.mirror(a), mid) }
        Step.BOUNCE_ROLL -> { val down = body(dy = 5f, arms = floatArrayOf(40f, 44f, 52f, 38f, 60f, 40f, 48f, 44f), legs = floatArrayOf(42f, 74f, 42f, 94f, 58f, 74f, 58f, 94f))
            val up = body(arms = floatArrayOf(40f, 40f, 50f, 46f, 60f, 44f, 50f, 36f), legs = floatArrayOf(44f, 72f, 42f, 94f, 56f, 72f, 58f, 94f))
            listOf(down, up) }
        Step.STAR_JUMPS -> { val out = body(dy = -6f, arms = floatArrayOf(36f, 12f, 26f, 2f, 64f, 12f, 74f, 2f), legs = floatArrayOf(40f, 66f, 30f, 86f, 60f, 66f, 70f, 86f))
            listOf(out, body(arms = LOW, legs = LEGS)) }
        Step.RUN_PUMP -> { val a = body(dy = -3f, arms = PUMP, legs = floatArrayOf(44f, 58f, 46f, 76f, 54f, 70f, 55f, 91f))
            listOf(a, MoveDemos.mirror(a)) }
        Step.JUMP_TWIST -> { val a = body(dy = -4f, hip = -4f, arms = floatArrayOf(44f, 36f, 58f, 34f, 64f, 34f, 74f, 30f), legs = floatArrayOf(44f, 70f, 46f, 90f, 52f, 70f, 56f, 90f))
            listOf(a, MoveDemos.mirror(a)) }
    }
}
