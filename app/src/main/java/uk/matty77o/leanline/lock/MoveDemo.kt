package uk.matty77o.leanline.lock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * How each move is done: a figure drawn by the app, moving through the key positions on a loop (no videos, works
 * offline), plus short steps and a tip. Front view for most moves; side view where that shows it better.
 */
object MoveDemos {
    /** Joints in a 100×100 box (y down, floor at 95): head, neck, pelvis, L elbow, L hand, R elbow, R hand, L knee, L foot, R knee, R foot. */
    class Pose(vararg v: Float) { val p = v.toList().chunked(2).map { Offset(it[0], it[1]) } }

    private val STAND = Pose(50f, 13f, 50f, 24f, 50f, 52f, 39f, 38f, 37f, 52f, 61f, 38f, 63f, 52f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f)
    fun mirror(a: Pose): Pose { val q = a.p.map { Offset(100 - it.x, it.y) }
        val o = listOf(q[0], q[1], q[2], q[5], q[6], q[3], q[4], q[9], q[10], q[7], q[8]); return Pose(*o.flatMap { listOf(it.x, it.y) }.toFloatArray()) }
    private fun lift(a: Pose, dy: Float) = Pose(*a.p.flatMap { listOf(it.x, it.y - dy) }.toFloatArray())

    // Side view (facing right): both arms and both legs drawn, so they overlap when together.
    private val SIDE = Pose(50f, 13f, 50f, 24f, 50f, 52f, 50f, 38f, 52f, 52f, 51f, 38f, 53f, 52f, 51f, 72f, 50f, 94f, 52f, 72f, 51f, 94f)
    private val SQUAT_SIDE = Pose(60f, 40f, 56f, 50f, 44f, 72f, 62f, 70f, 66f, 92f, 63f, 70f, 67f, 92f, 60f, 70f, 52f, 94f, 61f, 70f, 54f, 94f)
    private val PLANK = Pose(82f, 66f, 74f, 70f, 46f, 78f, 74f, 82f, 74f, 94f, 75f, 82f, 75f, 94f, 32f, 86f, 18f, 94f, 33f, 86f, 19f, 94f)
    private val JUMP_UP = lift(Pose(50f, 13f, 50f, 24f, 50f, 52f, 52f, 14f, 53f, 4f, 53f, 14f, 54f, 4f, 51f, 72f, 50f, 94f, 52f, 72f, 51f, 94f), 3f)
    private val TUCK = lift(Pose(50f, 13f, 50f, 24f, 50f, 50f, 56f, 36f, 62f, 44f, 57f, 36f, 63f, 44f, 62f, 46f, 52f, 62f, 63f, 46f, 53f, 62f), -8f)

    fun frames(m: Move): List<Pose> = when (m) {
        Move.JUMPING_JACKS -> listOf(STAND, lift(Pose(50f, 13f, 50f, 24f, 50f, 52f, 32f, 16f, 28f, 4f, 68f, 16f, 72f, 4f, 38f, 72f, 30f, 94f, 62f, 72f, 70f, 94f), 3f))
        Move.HIGH_KNEES -> {
            val a = Pose(50f, 13f, 50f, 24f, 50f, 52f, 39f, 38f, 37f, 52f, 61f, 38f, 58f, 28f, 44f, 54f, 44f, 72f, 54f, 72f, 55f, 94f)
            listOf(a, mirror(a))
        }
        Move.SQUATS -> listOf(Pose(50f, 13f, 50f, 24f, 50f, 52f, 40f, 34f, 44f, 32f, 60f, 34f, 56f, 32f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f),
            Pose(50f, 33f, 50f, 44f, 50f, 70f, 40f, 52f, 44f, 50f, 60f, 52f, 56f, 50f, 38f, 76f, 42f, 94f, 62f, 76f, 58f, 94f))
        Move.BURPEES -> listOf(SIDE, SQUAT_SIDE, PLANK, SQUAT_SIDE, JUMP_UP)
        Move.TUCK_JUMP_BURPEES -> listOf(SIDE, SQUAT_SIDE, PLANK, SQUAT_SIDE, TUCK)
        Move.LUNGES -> {
            val down = Pose(50f, 30f, 50f, 40f, 50f, 66f, 50f, 54f, 52f, 66f, 51f, 54f, 53f, 66f, 64f, 70f, 66f, 94f, 40f, 90f, 28f, 94f)
            val down2 = Pose(50f, 30f, 50f, 40f, 50f, 66f, 50f, 54f, 52f, 66f, 51f, 54f, 53f, 66f, 40f, 90f, 28f, 94f, 64f, 70f, 66f, 94f)
            listOf(SIDE, down, SIDE, down2)
        }
        Move.BUTT_KICKS -> {
            val a = Pose(50f, 13f, 50f, 24f, 50f, 52f, 56f, 38f, 60f, 30f, 44f, 38f, 42f, 48f, 50f, 74f, 36f, 62f, 52f, 72f, 51f, 94f)
            val b = Pose(50f, 13f, 50f, 24f, 50f, 52f, 44f, 38f, 42f, 48f, 56f, 38f, 60f, 30f, 51f, 72f, 50f, 94f, 50f, 74f, 36f, 62f)
            listOf(a, b)
        }
        Move.SKY_PUNCHES -> {
            val a = Pose(50f, 13f, 50f, 24f, 50f, 52f, 42f, 13f, 42f, 1f, 61f, 36f, 55f, 28f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f)
            listOf(a, mirror(a))
        }
        Move.TOE_TOUCHES -> {
            val wide = Pose(50f, 13f, 50f, 24f, 50f, 52f, 36f, 18f, 30f, 8f, 64f, 18f, 70f, 8f, 42f, 72f, 38f, 94f, 58f, 72f, 62f, 94f)
            // Bend at the hips: right hand reaches down to the left foot, other arm up behind.
            val reach = Pose(44f, 40f, 46f, 36f, 50f, 54f, 42f, 56f, 39f, 80f, 58f, 26f, 66f, 14f, 42f, 72f, 38f, 94f, 58f, 72f, 62f, 94f)
            listOf(wide, reach, wide, mirror(reach))
        }
        Move.MARCHING -> {
            val a = Pose(50f, 13f, 50f, 24f, 50f, 52f, 39f, 38f, 38f, 50f, 61f, 38f, 60f, 46f, 45f, 64f, 45f, 84f, 54f, 72f, 55f, 94f)
            listOf(a, STAND, mirror(a), STAND)
        }
        Move.MINI_SQUATS -> listOf(Pose(50f, 13f, 50f, 24f, 50f, 52f, 40f, 34f, 44f, 32f, 60f, 34f, 56f, 32f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f),
            Pose(50f, 20f, 50f, 31f, 50f, 59f, 40f, 41f, 44f, 39f, 60f, 41f, 56f, 39f, 43f, 76f, 45f, 94f, 57f, 76f, 55f, 94f))
        Move.SIDE_STEPS -> {
            val out = Pose(42f, 13f, 42f, 24f, 42f, 52f, 31f, 38f, 29f, 52f, 53f, 38f, 55f, 52f, 36f, 73f, 30f, 94f, 47f, 72f, 47f, 94f)
            listOf(STAND, out, STAND, mirror(out))
        }
        Move.ARM_RAISES -> listOf(SIDE, Pose(50f, 13f, 50f, 24f, 50f, 52f, 61f, 26f, 72f, 27f, 62f, 26f, 73f, 27f, 51f, 72f, 50f, 94f, 52f, 72f, 51f, 94f))
        Move.SKATERS -> {
            val a = Pose(34f, 20f, 36f, 30f, 40f, 56f, 46f, 44f, 54f, 52f, 28f, 44f, 24f, 56f, 38f, 74f, 36f, 94f, 46f, 78f, 58f, 92f)
            listOf(a, mirror(a))
        }
        Move.KNEE_TO_ELBOW -> {
            val hands = Pose(50f, 14f, 50f, 25f, 50f, 52f, 34f, 22f, 44f, 15f, 66f, 22f, 56f, 15f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f)
            val a = Pose(49f, 18f, 50f, 29f, 50f, 52f, 34f, 24f, 44f, 17f, 52f, 44f, 56f, 30f, 46f, 52f, 46f, 70f, 54f, 72f, 55f, 94f)
            listOf(hands, a, hands, mirror(a))
        }
        Move.SIDE_LUNGES -> {
            val wide = Pose(50f, 13f, 50f, 24f, 50f, 52f, 40f, 38f, 44f, 48f, 60f, 38f, 56f, 48f, 40f, 72f, 30f, 94f, 60f, 72f, 70f, 94f)
            val down = Pose(58f, 26f, 58f, 37f, 58f, 62f, 50f, 50f, 56f, 58f, 66f, 50f, 62f, 58f, 44f, 76f, 26f, 94f, 70f, 78f, 72f, 94f)
            listOf(wide, down, wide, mirror(down))
        }
        Move.SQUAT_JUMPS -> listOf(Pose(50f, 33f, 50f, 44f, 50f, 70f, 40f, 52f, 44f, 50f, 60f, 52f, 56f, 50f, 38f, 76f, 42f, 94f, 62f, 76f, 58f, 94f),
            lift(Pose(50f, 13f, 50f, 24f, 50f, 52f, 40f, 16f, 38f, 6f, 60f, 16f, 62f, 6f, 47f, 72f, 46f, 92f, 53f, 72f, 54f, 92f), 7f))
        Move.SIDE_ARM_RAISES -> listOf(STAND, Pose(50f, 13f, 50f, 24f, 50f, 52f, 36f, 26f, 22f, 26f, 64f, 26f, 78f, 26f, 46f, 72f, 45f, 94f, 54f, 72f, 55f, 94f))
    }

    fun steps(m: Move): List<String> = when (m) {
        Move.JUMPING_JACKS -> listOf("Stand tall, feet together, arms by your sides.", "Jump your feet apart and swing your arms up over your head.", "Jump back to the start. That's one.")
        Move.HIGH_KNEES -> listOf("Stand tall and jog on the spot.", "Drive each knee up to hip height.", "Pump your arms. Every knee counts.")
        Move.SQUATS -> listOf("Feet shoulder-width apart, arms out in front.", "Push your hips back and bend your knees until your thighs are near level.", "Stand back up straight. That's one.")
        Move.BURPEES -> listOf("Stand tall.", "Squat and put your hands on the floor.", "Step or kick your feet back into a plank.", "Bring your feet back in to your hands.", "Stand or jump up with your arms overhead.")
        Move.TUCK_JUMP_BURPEES -> listOf("Stand tall.", "Squat and put your hands on the floor.", "Kick your feet back into a plank.", "Bring your feet back in.", "Jump and tuck your knees up high.")
        Move.LUNGES -> listOf("Stand tall, hands on hips if you like.", "Take a big step forward and lower your back knee towards the floor.", "Push back up to standing, then swap legs. Each one counts.")
        Move.BUTT_KICKS -> listOf("Jog on the spot.", "Kick each heel up towards your bum.", "Keep your knees pointing down. Every kick counts.")
        Move.SKY_PUNCHES -> listOf("Stand with feet apart, fists by your chin.", "Punch one arm straight up above your head.", "Pull it back and punch with the other. Every punch counts.")
        Move.TOE_TOUCHES -> listOf("Stand with your feet wider than your hips, arms out.", "Bend at the hips and reach one hand down towards the opposite foot.", "Stand tall, then reach with the other hand. Each touch counts.")
        Move.MARCHING -> listOf("Stand tall, holding a chair or worktop if you like.", "Lift one knee a little, then put it down.", "Swap legs and keep a gentle rhythm. No jumping.")
        Move.MINI_SQUATS -> listOf("Feet hip-width apart, holding a chair if you like.", "Bend your knees a little, as if starting to sit down.", "Stand back up tall. Keep it small and comfortable.")
        Move.SIDE_STEPS -> listOf("Stand tall with your feet together.", "Step out to one side and bring the other foot to meet it.", "Step back the other way. Keep it gentle.")
        Move.ARM_RAISES -> listOf("Stand tall with your arms by your sides.", "Lift both arms out in front to shoulder height.", "Lower them slowly. Don't go above your head.")
        Move.SKATERS -> listOf("Stand on one foot, slightly bent.", "Leap sideways onto the other foot, swinging the back leg behind.", "Swing your arms across like a speed skater. Every leap counts.")
        Move.KNEE_TO_ELBOW -> listOf("Stand tall, hands lightly by your ears.", "Lift one knee and twist so the opposite elbow comes down to meet it.", "Stand tall and swap sides. Every knee counts.")
        Move.SIDE_LUNGES -> listOf("Stand with your feet wide, toes forward.", "Bend one knee and sit your hips back over it, keeping the other leg straight.", "Push back up to the middle, then do the other side.")
        Move.SQUAT_JUMPS -> listOf("Feet shoulder-width apart.", "Squat down, hips back, arms behind you.", "Spring up off the floor with your arms up, then land softly into the next squat.")
        Move.SIDE_ARM_RAISES -> listOf("Stand tall with your arms by your sides.", "Lift both arms out to the sides to shoulder height, like a T.", "Lower them slowly. Don't go above your head.")
    }

    fun tip(m: Move): String = when (m) {
        Move.JUMPING_JACKS, Move.HIGH_KNEES, Move.BUTT_KICKS, Move.SKATERS, Move.SQUAT_JUMPS -> "Land softly on the balls of your feet. Step instead of jumping if you need to."
        Move.KNEE_TO_ELBOW -> "Twist from your middle, not your neck. Keep your hands light."
        Move.SIDE_LUNGES -> "Keep the bent knee over your toes and your chest up. Only go as low as is comfortable."
        Move.SQUATS -> "Keep your heels down and your knees pointing the same way as your toes."
        Move.BURPEES, Move.TUCK_JUMP_BURPEES -> "Step back and in instead of jumping to make it easier. Keep your back straight in the plank."
        Move.LUNGES -> "Keep your front knee over your ankle, not past your toes. Hold onto something for balance if needed."
        Move.SKY_PUNCHES -> "Don't lock your elbows. Brace your tummy."
        Move.TOE_TOUCHES -> "Soft knees. Only reach as far as is comfortable: your shin is fine."
        Move.MARCHING, Move.MINI_SQUATS, Move.SIDE_STEPS, Move.ARM_RAISES, Move.SIDE_ARM_RAISES -> "Breathe out as you move and stop if anything pulls or hurts around your scar."
    }
    fun sideView(m: Move) = m in setOf(Move.BURPEES, Move.TUCK_JUMP_BURPEES, Move.LUNGES, Move.BUTT_KICKS, Move.ARM_RAISES)
}

/** The moving figure. [still] draws one key position (for reduced motion and screenshots). */
@Composable
fun MoveFigure(move: Move, modifier: Modifier = Modifier, colour: Color = uk.matty77o.leanline.ui.Immersive.Accent, stillIn: Boolean = false) {
    val frames = remember(move) { MoveDemos.frames(move) }
    PoseFigure(frames, (move.repSeconds * 1000 / frames.size).toFloat().coerceIn(350f, 900f), MoveDemos.sideView(move), modifier, colour, stillIn, key = move)
}

/** Draws a figure moving through [frames], [segMs] per frame (also used for the dance steps). */
@Composable
fun PoseFigure(frames: List<MoveDemos.Pose>, segMs: Float, side: Boolean = false, modifier: Modifier = Modifier, colour: Color = uk.matty77o.leanline.ui.Immersive.Accent,
               stillIn: Boolean = false, key: Any? = frames) {
    val still = stillIn || uk.matty77o.leanline.ui.LocalReducedMotion.current
    var t by remember(key) { mutableFloatStateOf(if (still) 1f else 0f) }
    val seg = segMs
    if (!still) LaunchedEffect(key) { val start = withFrameNanos { it }; while (true) withFrameNanos { t = (it - start) / 1_000_000f / seg } }
    val i = t.toInt() % frames.size
    val f = t - t.toInt()
    val e = (f * f * (3 - 2 * f)).let { if (f < 0.25f) 0f else ((f - 0.25f) / 0.75f).let { x -> x * x * (3 - 2 * x) } }   // hold, then ease
    val a = frames[i].p; val b = frames[(i + 1) % frames.size].p
    val pts = a.indices.map { Offset(a[it].x + (b[it].x - a[it].x) * e, a[it].y + (b[it].y - a[it].y) * e) }
    Canvas(modifier) {
        val s = minOf(size.width, size.height) / 100f
        val ox = (size.width - 100 * s) / 2; val oy = (size.height - 100 * s) / 2
        fun P(o: Offset) = Offset(ox + o.x * s, oy + o.y * s)
        val w = 5.5f * s
        val head = pts[0]; val neck = pts[1]; val pelvis = pts[2]
        val shoulderL = Offset(neck.x - 10, neck.y + 2); val shoulderR = Offset(neck.x + 10, neck.y + 2)
        val sL = if (side) neck else shoulderL; val sR = if (side) neck else shoulderR
        val hipL = if (side) pelvis else Offset(pelvis.x - 6, pelvis.y); val hipR = if (side) pelvis else Offset(pelvis.x + 6, pelvis.y)
        val back = colour.copy(alpha = 0.55f)
        fun limb(c: Color, o: List<Offset>) { for (k in 0 until o.size - 1) drawLine(c, P(o[k]), P(o[k + 1]), w, StrokeCap.Round) }
        drawLine(Color(0x33FFFFFF), Offset(ox, oy + 95 * s), Offset(ox + 100 * s, oy + 95 * s), 2f)
        // far-side limbs first, a little paler
        limb(back, listOf(sR, pts[5], pts[6])); limb(back, listOf(hipR, pts[9], pts[10]))
        limb(colour, listOf(neck, pelvis))
        if (!side) { limb(colour, listOf(shoulderL, shoulderR)); limb(colour, listOf(hipL, hipR)) }
        limb(colour, listOf(hipL, pts[7], pts[8])); limb(colour, listOf(sL, pts[3], pts[4]))
        drawCircle(colour, 7.5f * s, P(head))
    }
}

/** Small looping demo with a "How to" label; tap for the full how-to. */
@Composable
fun MoveDemoThumb(move: Move, onOpen: () -> Unit, still: Boolean = false) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xCC15110E)).clickable(onClick = onOpen).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        MoveFigure(move, Modifier.size(72.dp), stillIn = still)
        Text("How to ▸", color = uk.matty77o.leanline.ui.Immersive.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Full how-to over the camera: bigger figure, steps and a tip. Tap anywhere to go back. */
@Composable
fun MoveHowTo(move: Move, onClose: () -> Unit, still: Boolean = false) {
    Column(Modifier.fillMaxSize().background(uk.matty77o.leanline.ui.Immersive.brush(uk.matty77o.leanline.ui.Immersive.Mood.NIGHT)).clickable(onClick = onClose).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("How to do ${move.label}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        MoveFigure(move, Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), stillIn = still)
        MoveDemos.steps(move).forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("${i + 1}.", color = uk.matty77o.leanline.ui.Immersive.Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.width(22.dp))
                Text(s, color = Color.White, fontSize = 15.sp)
            }
        }
        Text("Tip: ${MoveDemos.tip(move)}", color = uk.matty77o.leanline.ui.Immersive.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Text("Tap to go back to the camera", color = uk.matty77o.leanline.ui.Immersive.Good, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
