package uk.matty77o.leanline.insights

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.engine.LemyStory
import uk.matty77o.leanline.ui.LeanTheme

/** Lemy's stories: full-screen pages that move on by themselves, like a short video. */
class StoryActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context, kind: LemyStory.Kind) = Intent(ctx, StoryActivity::class.java).putExtra("kind", kind.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val kind = runCatching { LemyStory.Kind.valueOf(intent.getStringExtra("kind") ?: "") }.getOrDefault(LemyInsights.kindForNow())
        LemyInsights.markSeen(this, kind)
        setContent { LeanTheme { StoryScreen(kind) { finish() } } }
    }
}

fun toneColour(t: LemyStory.Tone): Color = when (t) {
    LemyStory.Tone.WELCOME -> Color(0xFF3C3489); LemyStory.Tone.FOOD -> Color(0xFF993C1D); LemyStory.Tone.MOVE -> Color(0xFF085041)
    LemyStory.Tone.SLEEP -> Color(0xFF26215C); LemyStory.Tone.DRINK -> Color(0xFF0C447C); LemyStory.Tone.MOOD -> Color(0xFF72243E)
    LemyStory.Tone.WEIGHT -> Color(0xFF27500A); LemyStory.Tone.GLUCOSE -> Color(0xFF791F1F); LemyStory.Tone.PATTERN -> Color(0xFF712B13)
    LemyStory.Tone.WIN -> Color(0xFF633806); LemyStory.Tone.FOCUS -> Color(0xFF0C447C); LemyStory.Tone.OUTRO -> Color(0xFF444444)
    LemyStory.Tone.CHRISTMAS -> Color(0xFF0E5A3A); LemyStory.Tone.NEW_YEAR -> Color(0xFF1B1446); LemyStory.Tone.PERSONA -> Color(0xFF72243E)
}

/** Lemy's mood for each page. */
fun lemyMood(p: LemyStory.Page, kind: LemyStory.Kind): uk.matty77o.leanline.lemy.Mood = when (p.tone) {
    LemyStory.Tone.WELCOME -> if (kind == LemyStory.Kind.EVENING) uk.matty77o.leanline.lemy.Mood.HAPPY else uk.matty77o.leanline.lemy.Mood.HAPPY
    LemyStory.Tone.FOOD -> if (p.headline.contains("over")) uk.matty77o.leanline.lemy.Mood.WORRIED else uk.matty77o.leanline.lemy.Mood.CHEEKY
    LemyStory.Tone.MOVE, LemyStory.Tone.WEIGHT, LemyStory.Tone.WIN -> if (p.headline.startsWith("Up")) uk.matty77o.leanline.lemy.Mood.SURPRISED else uk.matty77o.leanline.lemy.Mood.PROUD
    LemyStory.Tone.SLEEP -> uk.matty77o.leanline.lemy.Mood.SLEEPY
    LemyStory.Tone.DRINK, LemyStory.Tone.GLUCOSE -> uk.matty77o.leanline.lemy.Mood.HAPPY
    LemyStory.Tone.MOOD -> if (p.headline.contains("tougher")) uk.matty77o.leanline.lemy.Mood.SAD else uk.matty77o.leanline.lemy.Mood.HAPPY
    LemyStory.Tone.PATTERN -> uk.matty77o.leanline.lemy.Mood.SURPRISED
    LemyStory.Tone.FOCUS -> uk.matty77o.leanline.lemy.Mood.CHEEKY
    LemyStory.Tone.CHRISTMAS, LemyStory.Tone.NEW_YEAR -> uk.matty77o.leanline.lemy.Mood.HAPPY
    LemyStory.Tone.PERSONA -> uk.matty77o.leanline.lemy.Mood.PROUD
    LemyStory.Tone.OUTRO -> if (kind == LemyStory.Kind.EVENING) uk.matty77o.leanline.lemy.Mood.SLEEPY else uk.matty77o.leanline.lemy.Mood.PROUD
}

@Composable
private fun StoryScreen(kind: LemyStory.Kind, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var story by remember { mutableStateOf<LemyStory.Story?>(null) }
    LaunchedEffect(kind) { story = runCatching { LemyInsights.story(ctx, kind) }.getOrNull() }
    val s = story
    if (s == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF26215C)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
        return
    }
    StoryPlayer(s, onClose)
}

@Composable
fun StoryPlayer(s: LemyStory.Story, onClose: () -> Unit, pageMs: Int = 6500, startPage: Int = 0, autoplay: Boolean = true, still: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(startPage) }
    var paused by remember { mutableStateOf(!autoplay) }
    val progress = remember { Animatable(0f) }
    val page = s.pages[index]
    val bg by animateColorAsState(toneColour(page.tone), tween(450), label = "bg")

    // Sounds (Wrapped and anything with sounds): start muted if the phone is on silent; the speaker button toggles.
    val hasSound = s.pages.any { it.sound != LemyStory.Sound.NONE }
    var soundOn by remember { mutableStateOf(hasSound && !still && !StorySound.startsMuted(ctx)) }
    LaunchedEffect(index, soundOn) { if (soundOn) StorySound.play(page.sound) else StorySound.stop() }
    DisposableEffect(Unit) { onDispose { StorySound.stop() } }

    LaunchedEffect(index, paused) {
        if (paused) { progress.stop(); return@LaunchedEffect }
        val readMs = (pageMs + (page.body.length + page.bullets.sumOf { it.length }) * 25).coerceAtMost(14_000)
        progress.animateTo(1f, tween(((1f - progress.value) * readMs).toInt(), easing = LinearEasing))
        if (index < s.pages.lastIndex) { progress.snapTo(0f); index++ } else paused = true
    }
    fun go(d: Int) = scope.launch { val n = (index + d).coerceIn(0, s.pages.lastIndex); progress.snapTo(if (d > 0 && n == index) 1f else 0f); index = n; if (n < s.pages.lastIndex) paused = false }

    Box(Modifier.fillMaxSize().background(bg).pointerInput(s) {
        detectTapGestures(
            onPress = { paused = true; val released = tryAwaitRelease(); if (released && index < s.pages.lastIndex) paused = false },
            onTap = { o -> if (o.x < size.width * 0.33f) go(-1) else go(1) })
    }) {
        StoryEffect(page.effect, still = still || uk.matty77o.leanline.ui.LocalReducedMotion.current)
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                s.pages.indices.forEach { i ->
                    val f = when { i < index -> 1f; i == index -> progress.value; else -> 0f }
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(s.subtitle, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                }
                if (hasSound) IconButton(onClick = { soundOn = !soundOn; StorySound.remember(ctx, soundOn) }) {
                    Text(if (soundOn) "🔊" else "🔇", fontSize = 20.sp)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            }
            AnimatedContent(index, Modifier.weight(1f), transitionSpec = {
                (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 10 }) togetherWith fadeOut(tween(200))
            }, label = "page") { i ->
                val p = s.pages[i]
                val reduced = still || uk.matty77o.leanline.ui.LocalReducedMotion.current
                Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.Center) {
                    // Lemy himself, bobbing along, with a mood to match the page. He climbs out of his cave on the first page.
                    // Gentle bob. Never started when motion is reduced (or for screenshots), so the screen can settle.
                    val bobAnim = remember { Animatable(0f) }
                    if (!reduced) LaunchedEffect(Unit) { while (true) { bobAnim.animateTo(-8f, tween(900)); bobAnim.animateTo(0f, tween(900)) } }
                    val dy = bobAnim.value
                    val mood = lemyMood(p, s.kind)
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { c -> uk.matty77o.leanline.lemy.LemyView(c).apply { cave = false; this.mood = mood; showInstantly() } },
                        update = { it.mood = mood },
                        modifier = Modifier.size(if (i == 0 || i == s.pages.lastIndex) 150.dp else 116.dp).graphicsLayer { translationY = dy * density })
                    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (p.emoji == "🐆") uk.matty77o.leanline.ui.LemyIcon(22.dp) else Text(p.emoji, style = MaterialTheme.typography.labelLarge)
                        Text("  ${p.kicker.uppercase()}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge) }
                    Text(p.headline, color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    p.stat?.let { st ->
                        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.Bottom) {
                            Text(st, color = Color.White, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold)
                            p.statLabel?.let { Text("  $it", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp)) }
                        }
                    }
                    if (p.body.isNotBlank()) Text(p.body, color = Color.White, style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp, modifier = Modifier.padding(top = 18.dp))
                    p.bullets.forEachIndexed { n, b ->
                        // Bullets drop in one after another.
                        val a = remember { Animatable(if (reduced) 1f else 0f) }
                        LaunchedEffect(Unit) { kotlinx.coroutines.delay(250L + n * 220L); a.animateTo(1f, tween(320)) }
                        Row(Modifier.padding(top = 12.dp).graphicsLayer { alpha = a.value; translationX = (1f - a.value) * 40f }) {
                            Text("✓  ", color = Color.White, fontWeight = FontWeight.Bold); Text(b, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if (i == s.pages.lastIndex) Row(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val btn = ButtonDefaults.filledTonalButtonColors(containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White)
                        uk.matty77o.leanline.ui.TonalPillButton(onClick = { StoryPdf.share(ctx, s, saveOnly = true) }, colors = btn, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("PDF", maxLines = 1) }
                        uk.matty77o.leanline.ui.TonalPillButton(onClick = { StoryPdf.share(ctx, s) }, colors = btn, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Share", maxLines = 1) }
                        uk.matty77o.leanline.ui.TonalPillButton(onClick = { scope.launch { progress.snapTo(0f); index = 0; paused = false } }, colors = btn, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Replay", maxLines = 1) }
                    }
                }
            }
            Text(if (paused && index < s.pages.lastIndex) "Paused · let go to carry on" else "Tap right for next · left for back · hold to pause",
                color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
