package uk.matty77o.leanline.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Leanline 3.0's full-screen moments (the exercise lock, seizure screens, blocked apps, Lemy's pep talks): a deep
 * gradient sky with slow drifting glows, Lemy in a soft halo, and frosted glass panels. Calm but special.
 */
object Immersive {
    enum class Mood(val top: Color, val bottom: Color, val glowA: Color, val glowB: Color) {
        /** Lemy's got your phone: warm ember. */
        WARM(Color(0xFF1A1020), Color(0xFF2A1410), Color(0xFFFF7A45), Color(0xFFB44DFF)),
        /** Rest and safety: deep calm blue. */
        CALM(Color(0xFF0A1024), Color(0xFF0B2230), Color(0xFF3E7BFA), Color(0xFF20C3B0)),
        /** Lemy talking: night violet. */
        NIGHT(Color(0xFF0E0C22), Color(0xFF1C1236), Color(0xFF7B5CFF), Color(0xFFFF6FA8)),
        /** Done it: fresh green. */
        WIN(Color(0xFF07160F), Color(0xFF0C2A1C), Color(0xFF2BD47D), Color(0xFF3EC8FF)),
        /** Urgent: deep red. */
        ALERT(Color(0xFF1E070B), Color(0xFF340C12), Color(0xFFFF4D5E), Color(0xFFFF9F2E))
    }
    val Text = Color(0xFFF6F4FF)
    val Sub = Color(0xFFCFCBE0)
    val Faint = Color(0xFF9C98B2)
    val Accent = Color(0xFFFFC56B)
    val Good = Color(0xFF7BE3A4)
    val Danger = Color(0xFFFF5A6A)

    fun brush(m: Mood) = Brush.verticalGradient(listOf(m.top, m.bottom))
}

/** The full-screen sky: gradient plus two softly drifting glows. */
@Composable
fun ImmersiveBackdrop(mood: Immersive.Mood, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val reduced = LocalReducedMotion.current
    val t = if (reduced) 0.5f else rememberInfiniteTransition(label = "sky").animateFloat(0f, 1f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "drift").value
    Box(modifier.fillMaxSize().background(Immersive.brush(mood)).drawBehind {
        val r = size.maxDimension * 0.55f
        drawCircle(Brush.radialGradient(listOf(mood.glowA.copy(alpha = 0.30f), Color.Transparent), center = Offset(size.width * (0.15f + 0.2f * t), size.height * 0.18f), radius = r),
            radius = r, center = Offset(size.width * (0.15f + 0.2f * t), size.height * 0.18f))
        drawCircle(Brush.radialGradient(listOf(mood.glowB.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * (0.9f - 0.2f * t), size.height * 0.85f), radius = r),
            radius = r, center = Offset(size.width * (0.9f - 0.2f * t), size.height * 0.85f))
    }, content = content)
}

/** Lemy in a soft glowing halo. */
@Composable
fun LemyHalo(mood: uk.matty77o.leanline.lemy.Mood, size: Dp = 132.dp, glow: Color = Immersive.Accent, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val pulse = if (reduced) 0.5f else rememberInfiniteTransition(label = "halo").animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "p").value
    Box(modifier.size(size).drawBehind {
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f + 0.15f * pulse), Color.Transparent)), radius = this.size.minDimension * 0.62f)
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.82f).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center) {
            AndroidView(factory = { c -> uk.matty77o.leanline.lemy.LemyView(c).apply { cave = false; showInstantly(); this.mood = mood; pettable = true } },
                update = { it.mood = mood }, modifier = Modifier.size(size * 0.72f))
        }
    }
}

/** A frosted glass panel for text on the sky. */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.07f))
        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp)).padding(20.dp), content = content)
