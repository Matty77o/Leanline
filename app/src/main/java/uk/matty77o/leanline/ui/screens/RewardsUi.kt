package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.data.RewardsPrefs
import uk.matty77o.leanline.engine.Rewards
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.GlassPanel
import uk.matty77o.leanline.ui.Immersive
import uk.matty77o.leanline.ui.ImmersiveBackdrop
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.LocalReducedMotion
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun f0(v: Double) = String.format(java.util.Locale.UK, "%,.0f", v)
private fun hhmm(min: Int) = if (min % 60 == 0) "${if (min / 60 > 12) min / 60 - 12 else min / 60}${if (min >= 12 * 60) "pm" else "am"}".replace("12pm", "midday") else "%d:%02d".format(min / 60, min % 60)

/** How far through a forfeit task you are, as (fraction, label), or null when it's an "avoid" task. */
fun taskProgress(t: Rewards.Task, c: Rewards.TaskCheck): Pair<Float, String>? = when (t) {
    Rewards.Task.WALK_5K -> (c.steps / 5000f) to "${f0(c.steps.toDouble())} / 5,000 steps"
    Rewards.Task.MORNING_3K -> (c.steps / 3000f) to "${f0(c.steps.toDouble())} / 3,000 steps"
    Rewards.Task.STEPS_8K -> (c.steps / 8000f) to "${f0(c.steps.toDouble())} / 8,000 steps"
    Rewards.Task.WATER -> (c.waterMl / 1500f) to "${f0(c.waterMl.toDouble())} / 1,500 ml"
    Rewards.Task.WORKOUT -> (c.workoutMin / 15.0).toFloat() to "${f0(c.workoutMin)} / 15 minutes"
    Rewards.Task.LOG_EARLY -> ((if (c.breakfast) 0.5f else 0f) + (if (c.lunch) 0.5f else 0f)) to
        listOf("breakfast" to c.breakfast, "lunch" to c.lunch).joinToString(" · ") { (n, ok) -> (if (ok) "✓ " else "○ ") + n }
    Rewards.Task.NO_SNACKS -> null
}

/** Today's forfeit: what slipped, the task, the penalty, and how it's going. */
@Composable
fun ForfeitCard(vm: AppViewModel, f: RewardsPrefs.Forfeit, check: Rewards.TaskCheck, tokens: Map<Rewards.Kind, Int>) {
    val red = OneUi.Red
    val applied = f.status == Rewards.Status.APPLIED
    AppCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(red.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(if (applied) f.penalty.emoji else f.task.emoji, fontSize = 22.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (applied) "Forfeit taken" else "Forfeit", style = MaterialTheme.typography.titleLarge)
                Text(f.reason, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (applied) {
            Text("Not done in time: ${f.penalty.text.replaceFirstChar { it.lowercase() }}." +
                (if (f.penalty == Rewards.Penalty.KCAL_300 || f.penalty == Rewards.Penalty.KCAL_TWO_DAYS) " Never below your safe minimum." else ""),
                style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(f.task.text, style = MaterialTheme.typography.titleMedium)
            Text("or ${f.penalty.text.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodyMedium, color = red)
            taskProgress(f.task, check)?.let { (frac, label) ->
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, color = red, trackColor = red.copy(alpha = 0.15f),
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                Text(label, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
            } ?: Text("Snacks logged before ${hhmm(f.task.deadlineMin)}: ${check.snackEntriesBeforeDeadline}", style = MaterialTheme.typography.bodySmall,
                color = Muted, modifier = Modifier.padding(top = 6.dp))
        }
        val kcalPenalty = f.penalty == Rewards.Penalty.KCAL_300 || f.penalty == Rewards.Penalty.KCAL_TWO_DAYS
        if (!applied || kcalPenalty) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            (tokens[Rewards.Kind.PASS] ?: 0).takeIf { it > 0 }?.let { n ->
                OutlinedButton(onClick = { vm.usePass(Rewards.Kind.PASS) }, modifier = Modifier.weight(1f)) { Text("🎟️ Pass ($n)") } }
            (tokens[Rewards.Kind.SHIELD] ?: 0).takeIf { it > 0 }?.let { n ->
                OutlinedButton(onClick = { vm.usePass(Rewards.Kind.SHIELD) }, modifier = Modifier.weight(1f)) { Text("🛡️ Shield ($n)") } }
        }
    }
}

/** A slim line on Today: what you've got, tap for the rewards page. */
@Composable
fun RewardsStrip(tokens: Map<Rewards.Kind, Int>) {
    val nav = LocalNav.current
    val have = Rewards.Kind.entries.filter { (tokens[it] ?: 0) > 0 }
    AppCard(onClick = { nav.push(Route.Rewards) }, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🏆", fontSize = 22.sp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Rewards", style = MaterialTheme.typography.titleMedium)
                Text(if (have.isEmpty()) "Nothing yet. They're hard to get." else have.joinToString("   ") { "${it.emoji} ${tokens[it]}" },
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = Muted)
        }
    }
}

@Composable
fun RewardsScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val r by vm.rewards.collectAsState()
    val reveals by vm.reveals.collectAsState()
    reveals.firstOrNull()?.let { RevealDialog(vm, it, r?.tokens.orEmpty()) }
    LaunchedEffect(m.day?.steps, m.baseKcal) { vm.refreshRewards(m.baseKcal, m.day?.steps ?: 0) }
    SubPage("Rewards", { nav.pop() }, "Hard to get. Worth it.") {
        val st = r
        if (st == null) { item { Text("Working it out…", color = Muted, modifier = Modifier.padding(20.dp)) }; return@SubPage }
        st.progress.forEach { p ->
            item(key = p.kind.name) {
                val have = st.tokens[p.kind] ?: 0
                AppCard(padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.kind.emoji, fontSize = 28.sp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.kind.title, style = MaterialTheme.typography.titleLarge)
                            Text(p.kind.gives, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("× $have", style = MaterialTheme.typography.titleLarge, color = if (have > 0) OneUi.Green else Muted)
                    }
                    Text(p.kind.how, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { p.run.toFloat() / p.kind.needs }, color = OneUi.Green,
                        trackColor = OneUi.Green.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                    Text("${p.run} of ${p.kind.needs} days in a row", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
                    when (p.kind) {
                        Rewards.Kind.DAY_OFF -> TakeBreakButton(Modifier.padding(top = 10.dp), have) { vm.startBreak() }
                        Rewards.Kind.PASS -> Text("Use it from a forfeit card.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
                        else -> if (have > 0) FilledTonalButton(onClick = { vm.useReward(p.kind) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                            Text("Use it now") }
                    }
                }
            }
        }
        item(key = "forfeits") {
            AppCard(padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("😈 Forfeits", style = MaterialTheme.typography.titleLarge)
                        Text("Slip up (over by ${f0(Rewards.OVER_BY)}+ kcal, nothing logged, or under ${f0(Rewards.LOW_STEPS.toDouble())} steps) and the next day " +
                            "you get a task with a deadline. Miss it and a penalty lands.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(checked = st.forfeitsOn, onCheckedChange = { vm.setForfeitsOn(it) })
                }
                Text("Tasks", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Rewards.Task.entries.forEach { Text("${it.emoji}  ${it.text}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                Text("Penalties", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
                Rewards.Penalty.entries.forEach { Text("${it.emoji}  ${it.text}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                Text("Never during a break, a safety pause or low sugars, or on a day you're told to go gentle. Your budget never drops below your safe minimum.",
                    style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item(key = "note") {
            Text("Break days, safety pauses and shielded days don't count either way: they never break a run. Everyone starts with one break.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
    }
}

// ---------- the reveal ----------

private data class Bit(val angle: Float, val speed: Float, val spin: Float, val color: Color, val w: Float, val h: Float, val delay: Float)

private val REWARD_COLOURS = listOf(Color(0xFFFFC56B), Color(0xFF7BE3A4), Color(0xFF3EC8FF), Color(0xFFFF6FA8), Color(0xFFB98CFF), Color.White)
private val FORFEIT_COLOURS = listOf(Color(0xFFFF4D5E), Color(0xFFFF9F2E), Color(0xFF7B1E2B), Color(0xFFFFD0D5), Color(0xFF2A0A10))

/** Full-screen: a box shakes, you tap it, it bursts open with light and confetti and the card flips in. */
@Composable
fun RevealDialog(vm: AppViewModel, r: AppViewModel.Reveal, tokens: Map<Rewards.Kind, Int>) {
    if (r.drops.size >= 2) { ToyBoxDialog(vm, r); return }
    val reduced = LocalReducedMotion.current
    val t = remember(r) { Animatable(if (reduced) 1f else 0f) }
    var opened by remember(r) { mutableStateOf(reduced) }
    LaunchedEffect(opened) { if (opened && t.value < 1f) t.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.ui.window.Dialog(onDismissRequest = { if (t.value >= 1f) vm.dismissReveal() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        RevealContent(r, t.value, opened, tokens,
            onOpen = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); opened = true },
            onClose = { vm.dismissReveal() },
            onUse = { k -> vm.dismissReveal(); vm.useReward(k) },
            onPass = { k -> vm.dismissReveal(); vm.usePass(k) },
            onWear = { item -> vm.dismissReveal(); vm.wearItem(item) })
    }
}

/** The reveal at time [t] (0 → 1 after tapping), so it can be drawn at any moment for screenshots. */
@Composable
fun RevealContent(r: AppViewModel.Reveal, t: Float, opened: Boolean, tokens: Map<Rewards.Kind, Int>,
                  onOpen: () -> Unit = {}, onClose: () -> Unit = {}, onUse: (Rewards.Kind) -> Unit = {}, onPass: (Rewards.Kind) -> Unit = {},
                  onWear: (uk.matty77o.leanline.lemy.LemyItem) -> Unit = {}) {
    val forfeit = r.forfeit != null
    val reduced = LocalReducedMotion.current
    val glow = if (forfeit) Color(0xFFFF4D5E) else Immersive.Accent
    val colours = if (forfeit) FORFEIT_COLOURS else REWARD_COLOURS
    val bits = remember(r) {
        val rnd = kotlin.random.Random(if (forfeit) 7 else 11)
        List(90) { Bit((rnd.nextFloat() * 2 * PI).toFloat(), 0.45f + rnd.nextFloat() * 0.9f, rnd.nextFloat() * 1440f - 720f,
            colours.random(rnd), 6f + rnd.nextFloat() * 10f, 10f + rnd.nextFloat() * 14f, rnd.nextFloat() * 0.12f) }
    }
    // Before it's opened the box wobbles and breathes; that loop only runs while waiting for the tap.
    val idle = if (!opened && !reduced) rememberInfiniteTransition(label = "box").animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "w").value else 0f

    ImmersiveBackdrop(if (forfeit) Immersive.Mood.ALERT else Immersive.Mood.WIN) {
        // Light rays and the burst.
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.40f)
            val flash = if (t in 0f..0.35f) sin(t / 0.35f * PI).toFloat() else 0f
            val rays = ((t - 0.05f) / 0.3f).coerceIn(0f, 1f)
            if (rays > 0f) rotate(t * 60f, c) {
                for (i in 0 until 14) {
                    val a = (i / 14f) * 2 * PI.toFloat()
                    val len = size.maxDimension * 0.75f * rays
                    val p1 = Offset(c.x + cos(a - 0.07f) * len, c.y + sin(a - 0.07f) * len)
                    val p2 = Offset(c.x + cos(a + 0.07f) * len, c.y + sin(a + 0.07f) * len)
                    val path = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }
                    drawPath(path, Brush.radialGradient(listOf(glow.copy(alpha = 0.32f), Color.Transparent), c, len))
                }
            }
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.25f + 0.55f * flash), Color.Transparent), c, size.minDimension * (0.35f + 0.5f * flash)),
                radius = size.minDimension * (0.35f + 0.5f * flash), center = c)
            if (flash > 0f) drawCircle(Color.White.copy(alpha = 0.55f * flash), radius = size.minDimension * 0.9f * (t / 0.35f), center = c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 18f * (1f - t / 0.35f)))
            // Confetti: flies out, slows, then falls and spins.
            if (t > 0.02f && t < 1f || (t >= 1f && !reduced)) bits.forEach { b ->
                val lt = ((t - b.delay) / (1f - b.delay)).coerceIn(0f, 1f)
                if (lt <= 0f) return@forEach
                val dist = size.minDimension * 0.62f * b.speed * (1f - (1f - lt) * (1f - lt))
                val fall = size.height * 0.35f * lt * lt
                val p = Offset(c.x + cos(b.angle) * dist, c.y + sin(b.angle) * dist + fall)
                rotate(b.spin * lt, p) {
                    drawRoundRect(b.color.copy(alpha = (1f - lt * 0.85f).coerceIn(0f, 1f)), Offset(p.x - b.w / 2, p.y - b.h / 2), Size(b.w, b.h), CornerRadius(3f))
                }
            }
        }

        Column(Modifier.fillMaxSize().padding(24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(0.6f))
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                // The box: wobbles while waiting, then pops and vanishes.
                val boxOut = (t / 0.22f).coerceIn(0f, 1f)
                if (boxOut < 1f) {
                    val wobble = sin(idle * 2 * PI * 3).toFloat() * (if (idle in 0.55f..0.95f) 9f else 2f)
                    val breathe = 1f + 0.04f * sin(idle * 2 * PI).toFloat()
                    Box(Modifier.size(190.dp).graphicsLayer {
                        rotationZ = wobble * (1f - boxOut)
                        scaleX = breathe * (1f + 0.5f * boxOut); scaleY = breathe * (1f + 0.5f * boxOut)
                        alpha = 1f - boxOut
                    }.clickable(remember { MutableInteractionSource() }, null, enabled = !opened) { onOpen() }) {
                        GiftBox(forfeit, r.drop?.rarity?.let { Color(it.color) })
                    }
                }
                // The card flips in with a little overshoot.
                val ct = ((t - 0.18f) / 0.5f).coerceIn(0f, 1f)
                if (ct > 0f) {
                    val over = 1f + 0.12f * sin(ct * PI).toFloat()
                    GlassPanel(Modifier.graphicsLayer {
                        rotationY = 90f * (1f - ct) * (1f - ct)
                        cameraDistance = 14f * density
                        scaleX = (0.4f + 0.6f * ct) * over; scaleY = (0.4f + 0.6f * ct) * over
                        alpha = ct
                    }) { RevealCard(r) }
                }
            }
            Spacer(Modifier.weight(0.4f))
            if (!opened) {
                Text(if (forfeit) "A forfeit has landed" else if (r.drop != null) "Something for ${uk.matty77o.leanline.lemy.LemyName.value}'s wardrobe" else "You've earned something", color = Immersive.Text, style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center)
                Text("Tap the box to open it", color = Immersive.Sub, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            } else {
                val bt = ((t - 0.7f) / 0.3f).coerceIn(0f, 1f)
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = bt; translationY = 40f * (1f - bt) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val k = r.kind
                    if (forfeit) {
                        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Immersive.Danger, contentColor = Color.White)) { Text("Challenge accepted", fontSize = 17.sp) }
                        listOf(Rewards.Kind.PASS, Rewards.Kind.SHIELD).filter { (tokens[it] ?: 0) > 0 }.forEach { pk ->
                            TextButton(onClick = { onPass(pk) }, modifier = Modifier.fillMaxWidth()) { Text("Use a ${pk.title.lowercase()} ${pk.emoji}", color = Immersive.Text) }
                        }
                    } else {
                        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Immersive.Good, contentColor = Color(0xFF07160F))) { Text("Brilliant", fontSize = 17.sp) }
                        if (r.drop != null) TextButton(onClick = { onWear(r.drop) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (r.drop.outfit == uk.matty77o.leanline.lemy.LemyOutfit.NAME_TAG) "Choose a new name" else "Put it on ${uk.matty77o.leanline.lemy.LemyName.value} now", color = Immersive.Text) }
                        else if (k != null && k != Rewards.Kind.PASS && k != Rewards.Kind.SHIELD && k != Rewards.Kind.DAY_OFF)
                            TextButton(onClick = { onUse(k) }, modifier = Modifier.fillMaxWidth()) { Text("Use it now", color = Immersive.Text) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun RevealCard(r: AppViewModel.Reveal) {
    val f = r.forfeit
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val drop = r.drop
        if (drop != null) {
            val rc = Color(drop.rarity.color)
            if (drop.outfit.slot == uk.matty77o.leanline.lemy.Slot.HEAD) uk.matty77o.leanline.ui.LemyIcon(120.dp, item = drop)
            else uk.matty77o.leanline.ui.LemyIcon(130.dp, headOnly = false, item = uk.matty77o.leanline.lemy.LemyItem.PLAIN, bodyItem = if (drop.outfit.slot == uk.matty77o.leanline.lemy.Slot.BODY) drop else null,
                neckItem = if (drop.outfit.slot == uk.matty77o.leanline.lemy.Slot.NECK) drop else null)
            Text(drop.rarity.label.uppercase() + " FIND", color = rc, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(drop.name, color = Immersive.Text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text(if (drop.outfit == uk.matty77o.leanline.lemy.LemyOutfit.NAME_TAG) r.dropWhy + ". You can give ${uk.matty77o.leanline.lemy.LemyName.value} a new name now."
                else r.dropWhy + ". Dress ${uk.matty77o.leanline.lemy.LemyName.value} in it from Me → ${uk.matty77o.leanline.lemy.LemyName.value} → Design your ${uk.matty77o.leanline.lemy.LemyName.value}.", color = Immersive.Faint, style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        } else if (f != null) {
            Text("😈", fontSize = 54.sp)
            Text("FORFEIT", color = Immersive.Danger, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(f.reason, color = Immersive.Sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Text("${f.task.emoji}  ${f.task.text}", color = Immersive.Text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp))
            Text("or", color = Immersive.Faint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
            Text("${f.penalty.emoji}  ${f.penalty.text}", color = Immersive.Danger, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        } else {
            val k = r.kind ?: return@Column
            Text(k.emoji, fontSize = 64.sp)
            Text(if (r.starter) "WELCOME GIFT" else "REWARD UNLOCKED", color = Immersive.Accent, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(k.title + if (r.count > 1) " × ${r.count}" else "", color = Immersive.Text, style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text(k.gives, color = Immersive.Sub, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text(if (r.starter) "Everyone gets one. After this, breaks are earned." else "For ${k.how.replaceFirstChar { it.lowercase() }}.",
                color = Immersive.Faint, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** A drawn gift box (gold for rewards, dark with a red ribbon for forfeits). */
@Composable
private fun GiftBox(forfeit: Boolean, tint: Color? = null) {
    val body = if (forfeit) listOf(Color(0xFF3A1020), Color(0xFF1C0710)) else if (tint != null) listOf(tint, tint.copy(red = tint.red * 0.6f, green = tint.green * 0.6f, blue = tint.blue * 0.6f))
        else listOf(Color(0xFF7B5CFF), Color(0xFF4B2FD1))
    val ribbon = if (forfeit) Color(0xFFFF4D5E) else Color(0xFFFFC56B)
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val lidH = h * 0.2f; val top = h * 0.3f
        drawRoundRect(Brush.verticalGradient(body), Offset(w * 0.1f, top + lidH * 0.6f), Size(w * 0.8f, h - top - lidH * 0.6f), CornerRadius(w * 0.06f))
        drawRoundRect(Brush.verticalGradient(body.reversed()), Offset(w * 0.04f, top), Size(w * 0.92f, lidH), CornerRadius(w * 0.05f))
        drawRect(ribbon, Offset(w * 0.44f, top), Size(w * 0.12f, h - top))
        drawRect(ribbon.copy(alpha = 0.85f), Offset(w * 0.04f, top + lidH * 0.35f), Size(w * 0.92f, lidH * 0.3f))
        // Bow
        drawOval(ribbon, Offset(w * 0.22f, top - h * 0.16f), Size(w * 0.28f, h * 0.18f))
        drawOval(ribbon, Offset(w * 0.50f, top - h * 0.16f), Size(w * 0.28f, h * 0.18f))
        drawCircle(ribbon.copy(red = ribbon.red * 0.85f), w * 0.07f, Offset(w * 0.5f, top - h * 0.03f))
        // Shine
        drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(w * 0.16f, top + lidH + h * 0.06f), Size(w * 0.08f, h * 0.3f), CornerRadius(w * 0.04f))
    }
    if (forfeit) Box(Modifier.fillMaxSize().padding(top = 92.dp), contentAlignment = Alignment.Center) { Text("😈", fontSize = 40.sp) }
}


// ---------- the toy box (two or more finds at once) ----------

/** Lemy hops over to a toy box, dives in (the box jiggles and rattles), and pulls each find out one by one. */
@Composable
fun ToyBoxDialog(vm: AppViewModel, r: AppViewModel.Reveal) {
    val reduced = LocalReducedMotion.current
    val t = remember(r) { Animatable(if (reduced) 1f else 0f) }
    var started by remember(r) { mutableStateOf(reduced) }
    LaunchedEffect(started) { if (started && t.value < 1f) t.animateTo(1f, tween(2200 + 650 * r.drops.size, easing = LinearEasing)) }
    LaunchedEffect(r) { if (!reduced) { kotlinx.coroutines.delay(350); started = true } }
    androidx.compose.ui.window.Dialog(onDismissRequest = { if (t.value >= 1f) vm.dismissReveal() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ToyBoxContent(r, t.value, onClose = { vm.dismissReveal() }, onWear = { vm.dismissReveal(); vm.wearItem(it) })
    }
}

@Composable
fun ToyBoxContent(r: AppViewModel.Reveal, t: Float, onClose: () -> Unit = {}, onWear: (uk.matty77o.leanline.lemy.LemyItem) -> Unit = {}) {
    val n = r.drops.size
    // Timeline: 0–.12 Lemy hops over, .12–.3 dives in (box jiggles), .3–.85 finds fly out, .85–1 Lemy pops back up
    val hop = (t / 0.12f).coerceIn(0f, 1f)
    val dive = ((t - 0.12f) / 0.18f).coerceIn(0f, 1f)
    val out = ((t - 0.85f) / 0.15f).coerceIn(0f, 1f)
    val rattle = if (t in 0.2f..0.85f) kotlin.math.sin(t * 160f) * 4f * (1f - ((t - 0.2f) / 0.65f)) else 0f
    val best = r.drops.maxByOrNull { it.first.rarity.ordinal }?.first
    ImmersiveBackdrop(Immersive.Mood.WIN) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val density = androidx.compose.ui.platform.LocalDensity.current.density
            val boxW = 190f * density; val boxH = 130f * density
            val boxX = w / 2f - boxW / 2f; val boxY = h * 0.56f
            // Where each find lands: a row (or two) above the box
            val cols = minOf(n, 3); val rows = (n + 2) / 3
            fun slot(i: Int): Offset {
                val row = i / 3; val inRow = minOf(3, n - row * 3); val col = i % 3
                val cell = 104f * density
                return Offset(w / 2f + (col - (inRow - 1) / 2f) * cell, h * 0.2f + row * 130f * density)
            }
            // The finds, flying out in arcs
            r.drops.forEachIndexed { i, (item, _) ->
                val start = 0.3f + i * (0.55f / n); val k = ((t - start) / 0.22f).coerceIn(0f, 1f)
                if (k > 0f) {
                    val from = Offset(w / 2f, boxY + 20f * density); val to = slot(i)
                    val e = 1f - (1f - k) * (1f - k)
                    val x = from.x + (to.x - from.x) * e
                    val y = from.y + (to.y - from.y) * e - kotlin.math.sin(k * PI.toFloat()) * 120f * density
                    val rc = Color(item.rarity.color)
                    Box(Modifier.offset { IntOffset((x - 48f * density).toInt(), (y - 48f * density).toInt()) }.size(96.dp)
                        .graphicsLayer { scaleX = 0.4f + 0.6f * e; scaleY = 0.4f + 0.6f * e; rotationZ = (1f - e) * 360f * (if (i % 2 == 0) 1f else -1f) },
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(92.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(rc.copy(alpha = 0.55f), Color.Transparent))))
                        if (item.outfit.slot == uk.matty77o.leanline.lemy.Slot.HEAD) uk.matty77o.leanline.ui.LemyIcon(70.dp, item = item)
                        else uk.matty77o.leanline.ui.LemyIcon(80.dp, headOnly = false, item = uk.matty77o.leanline.lemy.LemyItem.PLAIN, bodyItem = if (item.outfit.slot == uk.matty77o.leanline.lemy.Slot.BODY) item else null,
                            neckItem = if (item.outfit.slot == uk.matty77o.leanline.lemy.Slot.NECK) item else null)
                    }
                    if (k >= 1f) Text(item.rarity.label.uppercase(), color = rc, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                        modifier = Modifier.offset { IntOffset((to.x - 50f * density).toInt(), (to.y + 44f * density).toInt()) }.size(100.dp, 16.dp))
                }
            }
            // Lemy: hops in from the left, dives into the box, pops back up wearing the best find
            val lemyX = if (dive < 1f) (w * 0.12f + (w / 2f - w * 0.12f) * hop) else w / 2f
            val lemyY = when {
                dive <= 0f -> boxY - 70f * density - kotlin.math.sin(hop * PI.toFloat()) * 60f * density
                out <= 0f -> boxY - 70f * density + (dive * dive) * 120f * density - kotlin.math.sin(dive * PI.toFloat()) * 50f * density
                else -> boxY - 70f * density + (1f - out) * 120f * density - kotlin.math.sin(out * PI.toFloat()) * 40f * density
            }
            val showLemy = dive < 0.98f || out > 0f
            if (showLemy) Box(Modifier.offset { IntOffset((lemyX - 60f * density).toInt(), (lemyY - 60f * density).toInt()) }.size(120.dp)
                .graphicsLayer { rotationZ = if (dive in 0.01f..0.99f) dive * 160f else 0f; scaleX = if (dive in 0.01f..0.99f) 1f - dive * 0.3f else 1f; scaleY = scaleX }) {
                uk.matty77o.leanline.ui.LemyIcon(120.dp, headOnly = false, mood = if (out > 0f) uk.matty77o.leanline.lemy.Mood.PROUD else uk.matty77o.leanline.lemy.Mood.HAPPY,
                    item = if (out > 0f && best?.outfit?.slot == uk.matty77o.leanline.lemy.Slot.HEAD) best else uk.matty77o.leanline.lemy.LemySeason.outfit())
            }
            // The toy box (front drawn over Lemy so he disappears inside)
            Canvas(Modifier.offset { IntOffset(boxX.toInt(), boxY.toInt()) }.size(190.dp, 130.dp).graphicsLayer { rotationZ = rattle }) {
                val bw = size.width; val bh = size.height
                val lidOpen = if (t in 0.1f..0.9f) 1f else 0f
                drawRoundRect(Color(0xFF2E7DD1), Offset(0f, bh * 0.25f), androidx.compose.ui.geometry.Size(bw, bh * 0.75f), androidx.compose.ui.geometry.CornerRadius(18f, 18f))
                drawRoundRect(Color(0xFF1F5FA8), Offset(0f, bh * 0.25f), androidx.compose.ui.geometry.Size(bw, bh * 0.75f), androidx.compose.ui.geometry.CornerRadius(18f, 18f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                // Stars and a stripe
                drawRect(Color(0xFFFFC83D), Offset(0f, bh * 0.52f), androidx.compose.ui.geometry.Size(bw, bh * 0.1f))
                listOf(0.2f, 0.5f, 0.8f).forEach { fx -> drawCircle(Color.White.copy(alpha = 0.9f), 7f, Offset(bw * fx, bh * 0.8f)) }
                // The lid: flips up while Lemy's rummaging
                rotate(-110f * lidOpen, Offset(6f, bh * 0.25f)) {
                    drawRoundRect(Color(0xFF3B8EE6), Offset(-6f, bh * 0.12f), androidx.compose.ui.geometry.Size(bw + 12f, bh * 0.16f), androidx.compose.ui.geometry.CornerRadius(12f, 12f))
                }
            }
            // Title and buttons
            Column(Modifier.fillMaxWidth().padding(top = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (t < 0.3f) Text("$n finds for ${uk.matty77o.leanline.lemy.LemyName.value}!", color = Immersive.Text, style = MaterialTheme.typography.headlineSmall)
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp).navigationBarsPadding().graphicsLayer { alpha = out },
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(r.drops.map { it.second }.distinct().joinToString(" · "), color = Immersive.Faint, style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Button(onClick = onClose, enabled = out > 0.5f, modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Immersive.Good, contentColor = Color(0xFF07160F))) { Text("Brilliant", fontSize = 17.sp) }
                if (best != null) TextButton(onClick = { onWear(best) }, enabled = out > 0.5f, modifier = Modifier.fillMaxWidth()) {
                    Text("Put on the ${best.rarity.label.lowercase()} one: ${best.name}", color = Immersive.Text) }
            }
        }
    }
}
