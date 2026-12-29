package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Snack games: quick distractions for a craving moment. Just for fun: no calorie scores, and nothing to earn food.
 * Each game keeps its best score on this phone.
 */
enum class SnackGame(val title: String, val emoji: String, val blurb: String) {
    MATCH("Snack Match", "🃏", "Find the pairs"),
    POP("Fruit Pop", "🎈", "Tap the fruit before it floats away"),
    CATCH("Catch the Drops", "💧", "Slide ${uk.matty77o.leanline.lemy.LemyName.value} to catch the water"),
    WHACK("Whack-a-${uk.matty77o.leanline.lemy.LemyName.value}", "🐆", "Tap ${uk.matty77o.leanline.lemy.LemyName.value} when ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("pop", "pops")} up"),
    SEQUENCE("Fruit Sequence", "🧠", "Remember the order and repeat it"),
    SCRAMBLE("Word Scramble", "🔤", "Unscramble fruit and veg"),
    BREATHE("Calm Breaths", "🌬️", "Five slow breaths. No score")
}

object GameScores {
    private fun p(ctx: android.content.Context) = ctx.getSharedPreferences("snack_games", android.content.Context.MODE_PRIVATE)
    fun best(ctx: android.content.Context, g: SnackGame) = p(ctx).getInt(g.name, 0)
    /** Saves the score if it's a new best; returns true when it was. */
    fun submit(ctx: android.content.Context, g: SnackGame, score: Int): Boolean {
        if (score <= best(ctx, g)) return false
        p(ctx).edit().putInt(g.name, score).apply(); return true
    }
}

private val FRUIT = listOf("🍓", "🍉", "🍌", "🍇", "🥝", "🍍", "🍒", "🍑", "🍐", "🍊", "🍋", "🍎", "🍈", "🥭")

/** Score line, timer and a start/again button shared by the timed games. */
@Composable
private fun GameHeader(score: Int, best: Int, extra: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Score $score", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(extra, style = MaterialTheme.typography.titleMedium)
        Text("Best $best", style = MaterialTheme.typography.titleMedium, color = Muted)
    }
}

@Composable
private fun EndPanel(score: Int, newBest: Boolean, onAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (newBest) "🏆 New best: $score!" else "You scored $score", style = MaterialTheme.typography.titleLarge,
            color = if (newBest) OneUi.Orange else MaterialTheme.colorScheme.onSurface)
        uk.matty77o.leanline.ui.PillButton(onClick = onAgain, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Play again") }
    }
}

@Composable
private fun StartButton(text: String = "Start", onStart: () -> Unit) =
    uk.matty77o.leanline.ui.PillButton(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(text) }

private val arenaShape = RoundedCornerShape(24.dp)

// ---------- Fruit Pop ----------
private data class Floater(val id: Int, val emoji: String, val x: Float, var y: Float, val speed: Float, val gold: Boolean)

@Composable
fun FruitPopGame() {
    val ctx = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var timeLeft by remember { mutableFloatStateOf(30f) }
    var newBest by remember { mutableStateOf(false) }
    val items = remember { mutableStateListOf<Floater>() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }; var spawn = 0f; var id = 0
        while (running) {
            val now = withFrameNanos { it }; val dt = (now - last) / 1e9f; last = now
            timeLeft -= dt; spawn -= dt
            if (spawn <= 0f) {
                spawn = (0.65f - (30f - timeLeft) * 0.012f).coerceAtLeast(0.3f)
                val gold = Random.nextFloat() < 0.08f
                items += Floater(id++, if (gold) "⭐" else FRUIT.random(), 0.08f + Random.nextFloat() * 0.84f, -0.1f,
                    0.22f + Random.nextFloat() * 0.18f + (30f - timeLeft) * 0.006f, gold)
            }
            items.forEach { it.y += it.speed * dt }
            items.removeAll { it.y > 1.1f }
            tick++
            if (timeLeft <= 0f) { running = false; over = true; items.clear(); newBest = GameScores.submit(ctx, SnackGame.POP, score) }
        }
    }
    GameHeader(score, GameScores.best(ctx, SnackGame.POP), "⏱ ${timeLeft.coerceAtLeast(0f).roundToInt()}s")
    BoxWithConstraints(Modifier.fillMaxWidth().height(380.dp).padding(top = 10.dp).clip(arenaShape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF8FD3FF), Color(0xFFDDF3FF))))) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        val frame = tick; if (frame < 0) return@BoxWithConstraints
        items.toList().forEach { f -> androidx.compose.runtime.key(f.id) {
            Text(f.emoji, fontSize = if (f.gold) 40.sp else 36.sp,
                modifier = Modifier.offset { IntOffset((f.x * w).toInt() - 50, ((1f - f.y) * h).toInt() - 50) }
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {
                        score += if (f.gold) 5 else 1; items.removeAll { it.id == f.id } })
        } }
        if (!running && !over) Text("Tap every fruit before it floats off the top.\n⭐ = 5 points", textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(20.dp), color = Color(0xFF0D3550))
    }
    if (over) EndPanel(score, newBest) { score = 0; timeLeft = 30f; over = false; running = true }
    else if (!running) StartButton { score = 0; timeLeft = 30f; running = true }
}

// ---------- Catch the Drops ----------
private data class Drop(val id: Int, val x: Float, var y: Float, val speed: Float, val kind: Int) // 0 water, 1 star, 2 leaf (no points)

@Composable
fun CatchGame() {
    val ctx = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var lives by remember { mutableIntStateOf(3) }
    var newBest by remember { mutableStateOf(false) }
    var lemyX by remember { mutableFloatStateOf(0.5f) }
    val drops = remember { mutableStateListOf<Drop>() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }; var spawn = 0f; var id = 0; var t = 0f
        while (running) {
            val now = withFrameNanos { it }; val dt = (now - last) / 1e9f; last = now; t += dt; spawn -= dt
            if (spawn <= 0f) {
                spawn = (0.9f - t * 0.01f).coerceAtLeast(0.38f)
                val r = Random.nextFloat()
                drops += Drop(id++, 0.07f + Random.nextFloat() * 0.86f, -0.05f, 0.28f + t * 0.006f + Random.nextFloat() * 0.1f,
                    if (r < 0.1f) 1 else if (r < 0.25f) 2 else 0)
            }
            val caught = mutableListOf<Int>()
            drops.forEach { d ->
                d.y += d.speed * dt
                if (d.y in 0.86f..0.95f && kotlin.math.abs(d.x - lemyX) < 0.11f) {
                    caught += d.id; if (d.kind == 0) score += 1 else if (d.kind == 1) score += 3
                }
            }
            drops.removeAll { it.id in caught }
            val missed = drops.filter { it.y > 1.02f }
            if (missed.any { it.kind == 0 }) lives -= missed.count { it.kind == 0 }
            drops.removeAll { it.y > 1.02f }
            tick++
            if (lives <= 0) { running = false; over = true; drops.clear(); newBest = GameScores.submit(ctx, SnackGame.CATCH, score) }
        }
    }
    GameHeader(score, GameScores.best(ctx, SnackGame.CATCH), "❤️".repeat(lives.coerceAtLeast(0)) + "🤍".repeat((3 - lives).coerceIn(0, 3)))
    BoxWithConstraints(Modifier.fillMaxWidth().height(380.dp).padding(top = 10.dp).clip(arenaShape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF1E2A5A), Color(0xFF3B5BA8))))
        .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); lemyX = (lemyX + drag.x / size.width).coerceIn(0.06f, 0.94f) } }) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        val frame = tick; if (frame < 0) return@BoxWithConstraints
        drops.toList().forEach { d ->
            Text(when (d.kind) { 1 -> "⭐"; 2 -> "🍂"; else -> "💧" }, fontSize = 30.sp,
                modifier = Modifier.offset { IntOffset((d.x * w).toInt() - 40, (d.y * h).toInt() - 40) })
        }
        uk.matty77o.leanline.ui.LemyIcon(64.dp, headOnly = false, modifier = Modifier.offset { IntOffset((lemyX * w).toInt() - (32.dp).roundToPx(), (0.9f * h).toInt() - (50.dp).roundToPx()) })
        if (!running && !over) Text("Drag to slide ${uk.matty77o.leanline.lemy.LemyName.value}. Catch 💧 (+1) and ⭐ (+3).\nLeaves don't count. Miss 3 drops and it's over.",
            textAlign = TextAlign.Center, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(20.dp))
    }
    if (over) EndPanel(score, newBest) { score = 0; lives = 3; over = false; running = true }
    else if (!running) StartButton { score = 0; lives = 3; running = true }
}

// ---------- Whack-a-Lemy ----------
@Composable
fun WhackGame() {
    val ctx = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var timeLeft by remember { mutableIntStateOf(30) }
    var newBest by remember { mutableStateOf(false) }
    var lemyAt by remember { mutableIntStateOf(-1) }
    var sleepyAt by remember { mutableIntStateOf(-1) }
    var hitAt by remember { mutableIntStateOf(-1) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val start = System.currentTimeMillis()
        while (running) {
            val elapsed = (System.currentTimeMillis() - start) / 1000
            timeLeft = (30 - elapsed).toInt()
            if (timeLeft <= 0) { running = false; over = true; lemyAt = -1; sleepyAt = -1; newBest = GameScores.submit(ctx, SnackGame.WHACK, score); break }
            lemyAt = (0 until 9).random(); sleepyAt = if (Random.nextFloat() < 0.3f) ((0 until 9) - lemyAt).random() else -1; hitAt = -1
            delay((900 - elapsed * 18).coerceAtLeast(420))
            lemyAt = -1; sleepyAt = -1
            delay(160)
        }
    }
    GameHeader(score, GameScores.best(ctx, SnackGame.WHACK), "⏱ ${timeLeft}s")
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(arenaShape).background(Color(0xFF6DBE6A)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (0 until 3).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 3).forEach { c ->
                    val i = r * 3 + c
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(0xFF4A2F1B))
                        .clickable(enabled = running) {
                            if (i == lemyAt) { score += 1; hitAt = i; lemyAt = -1 }
                            else if (i == sleepyAt) { score = (score - 1).coerceAtLeast(0); sleepyAt = -1 }
                        }, contentAlignment = Alignment.Center) {
                        when (i) {
                            lemyAt -> uk.matty77o.leanline.ui.LemyIcon(56.dp, mood = uk.matty77o.leanline.lemy.Mood.CHEEKY)
                            sleepyAt -> uk.matty77o.leanline.ui.LemyIcon(56.dp, mood = uk.matty77o.leanline.lemy.Mood.SLEEPY)
                            hitAt -> Text("💥", fontSize = 40.sp)
                            else -> {}
                        }
                    }
                }
            }
        }
    }
    uk.matty77o.leanline.ui.MoreText("Tap cheeky ${uk.matty77o.leanline.lemy.LemyName.value} for a point. Leave sleepy ${uk.matty77o.leanline.lemy.LemyName.value} alone: ${uk.matty77o.leanline.lemy.LemyP.theyre} napping (−1).", modifier = Modifier.padding(top = 6.dp))
    if (over) EndPanel(score, newBest) { score = 0; timeLeft = 30; over = false; running = true }
    else if (!running) StartButton { score = 0; timeLeft = 30; running = true }
}

// ---------- Fruit Sequence ----------
@Composable
fun SequenceGame() {
    val ctx = LocalContext.current
    val pads = listOf("🍓" to Color(0xFFFF6B7A), "🍌" to Color(0xFFFFD35C), "🥝" to Color(0xFF7BD389), "🍇" to Color(0xFF7A8CFF))
    val seq = remember { mutableStateListOf<Int>() }
    var lit by remember { mutableIntStateOf(-1) }
    var pos by remember { mutableIntStateOf(0) }
    var showing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var newBest by remember { mutableStateOf(false) }
    var playKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(playKey) {
        if (playKey == 0) return@LaunchedEffect
        showing = true; delay(600)
        for (i in seq) { lit = i; delay(520); lit = -1; delay(200) }
        showing = false; pos = 0
    }
    fun nextRound() { seq += (0 until 4).random(); playKey++ }
    val score = (seq.size - 1).coerceAtLeast(0)
    GameHeader(if (over) score else score, GameScores.best(ctx, SnackGame.SEQUENCE), if (showing) "Watch…" else if (started && !over) "Your turn" else "")
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pads.chunked(2).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { c, (e, col) ->
                    val i = r * 2 + c
                    Box(Modifier.weight(1f).aspectRatio(1.3f).clip(RoundedCornerShape(28.dp))
                        .background(if (lit == i) col else col.copy(alpha = 0.35f))
                        .clickable(enabled = started && !showing && !over) {
                            scope.launch { lit = i; delay(160); lit = -1 }
                            if (seq[pos] == i) { pos++; if (pos == seq.size) scope.launch { delay(400); nextRound() } }
                            else { over = true; newBest = GameScores.submit(ctx, SnackGame.SEQUENCE, score) }
                        }, contentAlignment = Alignment.Center) {
                        Text(e, fontSize = 44.sp, modifier = Modifier.scale(if (lit == i) 1.25f else 1f))
                    }
                }
            }
        }
    }
    if (over) EndPanel(score, newBest) { seq.clear(); over = false; started = true; nextRound() }
    else if (!started) StartButton { started = true; seq.clear(); nextRound() }
}

// ---------- Word Scramble ----------
private val WORDS = listOf("BANANA", "APPLE", "CARROT", "MANGO", "LEMON", "ORANGE", "GRAPE", "CHERRY", "POTATO", "BROCCOLI",
    "PEAR", "PLUM", "PEACH", "ONION", "MELON", "KIWI", "LETTUCE", "SPINACH", "CUCUMBER", "TOMATO", "RADISH", "CELERY", "LIME",
    "TURNIP", "PARSNIP", "PUMPKIN", "SPROUT", "CABBAGE", "APRICOT", "PAPAYA", "LEEK", "BEETROOT", "SWEDE", "COURGETTE", "AVOCADO")

@Composable
fun ScrambleGame() {
    val ctx = LocalContext.current
    var round by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }
    var newBest by remember { mutableStateOf(false) }
    var game by remember { mutableIntStateOf(0) }
    val words = remember(game) { WORDS.shuffled().take(5) }
    val word = words.getOrNull(round)
    val letters = remember(word) {
        val w = word ?: return@remember emptyList<Char>()
        var s = w.toList().shuffled(); while (s.joinToString("") == w) s = w.toList().shuffled(); s
    }
    val used = remember(word) { mutableStateListOf<Int>() }
    var hints by remember(word) { mutableIntStateOf(0) }
    var wrong by remember(word) { mutableStateOf(false) }
    val done = started && word == null
    GameHeader(score, GameScores.best(ctx, SnackGame.SCRAMBLE), if (started && !done) "Word ${round + 1} of 5" else "")
    if (!started) { Text("Five fruit and veg words, all jumbled up. Tap the letters in the right order.", modifier = Modifier.padding(top = 10.dp))
        StartButton { started = true; round = 0; score = 0; newBest = false }; return }
    if (done) { EndPanel(score, newBest) { game++; round = 0; score = 0; newBest = false }; return }
    val guess = used.map { letters[it] }.joinToString("")
    Text(word!!.indices.joinToString(" ") { i -> guess.getOrNull(i)?.toString() ?: if (i < hints) word[i].toString().lowercase() else "_" },
        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        color = if (wrong) OneUi.Red else MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
    letters.chunked(5).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            row.forEachIndexed { c, ch ->
                val i = r * 5 + c
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (i in used) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = i !in used) {
                        wrong = false; used += i
                        if (used.size == word.length) {
                            if (used.map { letters[it] }.joinToString("") == word) {
                                score += (3 - hints).coerceAtLeast(1); round++
                                if (round >= words.size) newBest = GameScores.submit(ctx, SnackGame.SCRAMBLE, score)
                            } else { wrong = true; used.clear() }
                        }
                    }, contentAlignment = Alignment.Center) {
                    Text(ch.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { used.clear(); wrong = false }, modifier = Modifier.weight(1f)) { Text("Clear") }
        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { if (hints < word.length - 1) hints++ }, modifier = Modifier.weight(1f)) { Text("Hint") }
        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { round++; if (round >= words.size) newBest = GameScores.submit(ctx, SnackGame.SCRAMBLE, score) }, modifier = Modifier.weight(1f)) { Text("Skip") }
    }
    Text("3 points a word, 1 less for each hint.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
}

// ---------- Calm Breaths ----------
@Composable
fun BreatheGame() {
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Tap start when you're ready") }
    var breath by remember { mutableIntStateOf(0) }
    val grow = remember { Animatable(0.45f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        for (b in 1..5) {
            breath = b
            phase = "Breathe in…"; grow.animateTo(1f, tween(4000))
            phase = "Hold…"; delay(4000)
            phase = "And out…"; grow.animateTo(0.45f, tween(6000))
        }
        phase = "Well done. How's the craving now?"; running = false
    }
    Box(Modifier.fillMaxWidth().height(300.dp).padding(top = 10.dp).clip(arenaShape).background(Color(0xFFE7F1FF)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).scale(grow.value).clip(CircleShape)
            .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF9CC9FF), Color(0xFF4E8DF5)))))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(phase, style = MaterialTheme.typography.titleLarge, color = Color(0xFF0E2A55), textAlign = TextAlign.Center)
            if (breath > 0) Text("Breath $breath of 5", color = Color(0xFF0E2A55))
        }
    }
    if (!running) StartButton(if (breath == 0) "Start" else "Again") { breath = 0; running = true }
}

/** The games hub: tiles for each game; tapping one opens it in place. */
@Composable
fun SnackGamesHub(onPick: (SnackGame) -> Unit) {
    val ctx = LocalContext.current
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    AppCard(padding = 16.dp) {
        SnackGame.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { g ->
                    Column(Modifier.weight(1f).heightIn(min = 124.dp).clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable {
                            if (plus || g.ordinal < 2) onPick(g) else nav.push(uk.matty77o.leanline.ui.Route.Plus(uk.matty77o.leanline.plus.PlusFeature.ALL_GAMES)) }.padding(14.dp)) {
                        if (g == SnackGame.WHACK) uk.matty77o.leanline.ui.LemyIcon(36.dp, mood = uk.matty77o.leanline.lemy.Mood.CHEEKY) else Text(g.emoji, fontSize = 30.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(g.title + if (!plus && g.ordinal >= 2) " 🔒" else "", style = MaterialTheme.typography.titleMedium, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(if (g == SnackGame.BREATHE || g == SnackGame.MATCH) g.blurb else GameScores.best(ctx, g).let { if (it > 0) "Best $it" else g.blurb },
                            style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 2, minLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SnackGameCard(g: SnackGame) {
    AppCard(padding = 18.dp) {
        Text((if (g == SnackGame.WHACK) "" else "${g.emoji} ") + g.title, style = MaterialTheme.typography.titleLarge)
        when (g) {
            SnackGame.POP -> FruitPopGame()
            SnackGame.CATCH -> CatchGame()
            SnackGame.WHACK -> WhackGame()
            SnackGame.SEQUENCE -> SequenceGame()
            SnackGame.SCRAMBLE -> ScrambleGame()
            SnackGame.BREATHE -> BreatheGame()
            SnackGame.MATCH -> {}
        }
    }
}
