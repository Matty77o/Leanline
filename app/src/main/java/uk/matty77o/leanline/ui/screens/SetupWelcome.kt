package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.LocalReducedMotion
import kotlin.math.sin
import kotlin.random.Random

private val Night = Color(0xFF10122A)
private val Deep = Color(0xFF1E2152)
private val Amber = Color(0xFFF2B24F)
private val Ring = Color(0xFF23B26D)

/** The very first screen: a big hello from Lemy before any questions. */
@Composable
fun SetupWelcome(onStart: () -> Unit) {
    val reduced = LocalReducedMotion.current
    // Things arrive one after another: Lemy, the title, the words, the promises, the button.
    val parts = List(6) { remember { Animatable(if (reduced) 1f else 0f) } }
    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        parts.forEachIndexed { i, a -> delay(if (i == 0) 250 else 260); launch { a.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 160f)) } }
    }
    fun Modifier.arrive(i: Int) = graphicsLayer { alpha = parts[i].value.coerceIn(0f, 1f); translationY = (1f - parts[i].value) * 70f }

    val t = rememberInfiniteTransition(label = "welcome")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "drift")
    val glow by t.animateFloat(0.75f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "glow")
    val stars = remember { val r = Random(7); List(46) { Triple(r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 2.4f) } }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Night, Deep, Color(0xFF2C2560))))) {
        // A slow starry sky with a warm glow behind Lemy.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = 0.32f * glow), Color.Transparent), center = Offset(size.width / 2, size.height * 0.3f),
                radius = size.width * 0.75f), size.width * 0.75f, Offset(size.width / 2, size.height * 0.3f))
            stars.forEachIndexed { i, (x, y, r) ->
                val twinkle = if (reduced) 0.7f else 0.45f + 0.55f * ((sin((drift * 6.283f * 3) + i) + 1f) / 2f)
                val yy = ((y + (if (reduced) 0f else drift * 0.08f)) % 1f) * size.height
                drawCircle(Color.White.copy(alpha = twinkle * 0.8f), r, Offset(x * size.width, yy))
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(28.dp))
            Box(Modifier.arrive(0), contentAlignment = Alignment.Center) {
                AndroidView(factory = { c -> LemyView(c).apply { cave = true; mood = Mood.HAPPY; if (reduced) showInstantly() else emerge() } },
                    modifier = Modifier.size(250.dp, 200.dp))
            }
            Text("Welcome to", color = Color.White.copy(alpha = 0.8f), fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.arrive(1).padding(top = 8.dp))
            Text("Lemy", color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp, modifier = Modifier.arrive(1))
            Text("Lose weight. Not the will to live.", color = Amber, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.arrive(2).padding(top = 2.dp))
            Text("I'm ${uk.matty77o.leanline.lemy.LemyName.value}, a leopard cub who'll count with you, cheer you on, and nag you off the sofa now and then. " +
                "No shame, no faff, just small wins that add up.",
                color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, modifier = Modifier.arrive(3).padding(top = 16.dp))
            Column(Modifier.arrive(4).padding(top = 22.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "🇬🇧" to "UK foods and supermarkets built in, barcodes too",
                    "🐆" to "A cub who grows, dresses up and learns tricks as you go",
                    "🔒" to "Your diary stays on your phone. No account needed",
                ).forEach { (e, line) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.09f)).padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(e, fontSize = 22.sp); Spacer(Modifier.width(12.dp))
                        Text(line, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp)
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
            uk.matty77o.leanline.ui.PillButton(onClick = onStart, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Night),
                modifier = Modifier.arrive(5).fillMaxWidth().heightIn(min = 60.dp).padding(top = 18.dp)) {
                Text("Let's get started", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Text("Takes about 3 minutes. You can change anything later.", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                modifier = Modifier.arrive(5).padding(top = 10.dp, bottom = 18.dp))
        }
    }
}

/** Confetti over the last setup page. */
@Composable
fun SetupConfetti(modifier: Modifier = Modifier) {
    if (LocalReducedMotion.current) return
    val t = rememberInfiniteTransition(label = "confetti")
    val fall by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "fall")
    val bits = remember {
        val r = Random(3); val cols = listOf(Amber, Ring, Color(0xFF3E7BFA), Color(0xFFE5404A), Color(0xFFB36AE2))
        List(60) { listOf(r.nextFloat(), 0.5f + r.nextFloat(), r.nextFloat() * 6.28f, 5f + r.nextFloat() * 7f, r.nextFloat()) to cols[r.nextInt(cols.size)] }
    }
    Canvas(modifier.fillMaxSize()) {
        bits.forEach { (v, c) ->
            val p = (fall * v[1] + v[4]) % 1f
            val x = (v[0] + sin(p * 6.28f + v[2]) * 0.03f) * size.width
            drawCircle(c, v[3] * (0.6f + 0.4f * sin(p * 12f + v[2]).let { kotlin.math.abs(it) }), Offset(x, -20f + p * (size.height + 40f)))
        }
    }
}
