package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.LemyIcon
import uk.matty77o.leanline.ui.LocalReducedMotion
import kotlin.random.Random

/** A short full-screen moment for challenges: joining, winning the week, or someone else winning it. */
object Cheer {
    enum class Kind { JOIN, WIN, LOSE }
}

private data class CheerBit(val x: Float, val speed: Float, val drift: Float, val spin: Float, val size: Float, val colour: Color, val delay: Float)

@Composable
fun Celebration(kind: Cheer.Kind, who: String?, onDone: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val name = uk.matty77o.leanline.lemy.LemyName.value
    val (title, line, mood) = when (kind) {
        Cheer.Kind.JOIN -> Triple("You're in! 🏁", "Let the races begin. $name will keep score.", Mood.CHEEKY)
        Cheer.Kind.WIN -> Triple("You won the week! 🏆", "Brilliant effort. $name is doing a victory lap for you.", Mood.PROUD)
        Cheer.Kind.LOSE -> Triple("${who ?: "Someone"} won this week", "So close! New week, new race. $name reckons you've got this one.", Mood.HAPPY)
    }
    // Lemy bounces in, then keeps bobbing (or jumping for joy when you've won).
    val pop = remember { Animatable(if (reduced) 1f else 0.3f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f))
        delay(5500); onDone()
    }
    val t = rememberInfiniteTransition(label = "party")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (kind == Cheer.Kind.WIN) 520 else 900, easing = LinearEasing), RepeatMode.Reverse), label = "bob")
    val fall by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "fall")
    val bits = remember {
        val r = Random(kind.ordinal + 7)
        val cols = when (kind) {
            Cheer.Kind.LOSE -> listOf(Color(0xFF9DBBFF), Color(0xFFB8E0D2), Color(0xFFFFE08A))
            else -> listOf(Color(0xFFF2B24F), Color(0xFF23B26D), Color(0xFF3E7BFA), Color(0xFFE5404A), Color(0xFFB36AE2), Color(0xFFFFFFFF))
        }
        List(if (kind == Cheer.Kind.LOSE) 22 else 70) {
            CheerBit(r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, (r.nextFloat() - 0.5f) * 0.15f, r.nextFloat() * 720f, 6f + r.nextFloat() * 8f, cols[r.nextInt(cols.size)], r.nextFloat())
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xCC0E1020))
        .clickable(remember { MutableInteractionSource() }, null) { onDone() }, contentAlignment = Alignment.Center) {
        if (!reduced) Canvas(Modifier.fillMaxSize()) {
            bits.forEach { b ->
                val p = ((fall * b.speed + b.delay) % 1f)
                val x = (b.x + b.drift * p) * size.width
                val y = -40f + p * (size.height + 80f)
                rotate(b.spin * p, Offset(x, y)) {
                    if (kind == Cheer.Kind.LOSE) drawCircle(b.colour.copy(alpha = 0.7f), b.size * 0.7f, Offset(x, y))
                    else drawRect(b.colour, Offset(x - b.size / 2, y - b.size / 3), Size(b.size, b.size * 0.6f))
                }
            }
        }
        Column(Modifier.padding(28.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(36.dp)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val jump = if (reduced) 0f else bob * (if (kind == Cheer.Kind.WIN) -28f else -10f)
            LemyIcon(150.dp, Modifier.graphicsLayer {
                scaleX = pop.value; scaleY = pop.value; translationY = jump
                rotationZ = if (reduced || kind != Cheer.Kind.JOIN) 0f else (bob - 0.5f) * 10f
            }, mood = mood, headOnly = false)
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(line, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            uk.matty77o.leanline.ui.PillButton(onClick = onDone, modifier = Modifier.padding(top = 6.dp)) { Text(if (kind == Cheer.Kind.LOSE) "Bring it on" else "Let's go", fontSize = 16.sp) }
        }
    }
}
