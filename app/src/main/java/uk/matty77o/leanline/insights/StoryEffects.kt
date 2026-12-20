package uk.matty77o.leanline.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import uk.matty77o.leanline.engine.LemyStory
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Snow, confetti, fireworks or sparkles drawn over a story page. Still (one frame) when motion is reduced. */
@Composable
fun StoryEffect(effect: LemyStory.Effect, still: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    if (effect == LemyStory.Effect.NONE) return
    var t by remember(effect) { mutableFloatStateOf(if (still) 1.2f else 0f) }
    if (!still) LaunchedEffect(effect) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> t = (now - start) / 1_000_000_000f }
    }
    val seeds = remember(effect) { val r = Random(effect.ordinal * 31 + 5); List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    val confetti = remember { listOf(Color(0xFFEF9F27), Color(0xFFE24B4A), Color(0xFF5DCAA5), Color(0xFF85B7EB), Color(0xFFED93B1), Color(0xFFFAC775)) }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        when (effect) {
            LemyStory.Effect.SNOW -> seeds.forEach { (a, b, c, d) ->
                val speed = 0.04f + c * 0.08f
                val y = ((b + t * speed) % 1f) * (h + 40) - 20
                val x = a * w + sin((t * (0.6f + d) + a * 9).toDouble()).toFloat() * 18f
                drawCircle(Color.White.copy(alpha = 0.55f + 0.4f * d), radius = 2.5f + c * 5f, center = Offset(x, y))
            }
            LemyStory.Effect.CONFETTI -> seeds.forEachIndexed { n, (a, b, c, d) ->
                val y = ((b * 0.6f - 0.3f + t * (0.12f + c * 0.1f)) % 1.1f) * h
                val x = a * w + sin((t * 2 + n).toDouble()).toFloat() * 24f
                rotate(t * 180f * (0.5f + d) + n * 20, Offset(x, y)) {
                    drawRect(confetti[n % confetti.size], topLeft = Offset(x - 6, y - 3), size = Size(12f + c * 6, 6f))
                }
            }
            LemyStory.Effect.FIREWORKS -> (0 until 4).forEach { k ->
                val cycle = 2.2f; val local = ((t + k * 0.55f) % cycle) / cycle
                val r0 = Random(k * 97 + ((t + k * 0.55f) / cycle).toInt() * 13)
                val cx = (0.15f + r0.nextFloat() * 0.7f) * w; val cy = (0.1f + r0.nextFloat() * 0.35f) * h
                val col = confetti[(k + ((t + k * 0.55f) / cycle).toInt()) % confetti.size]
                val radius = local * w * 0.28f; val alpha = (1f - local).coerceIn(0f, 1f)
                repeat(18) { j ->
                    val ang = j * (2 * Math.PI / 18)
                    val p = Offset(cx + cos(ang).toFloat() * radius, cy + sin(ang).toFloat() * radius + local * local * 60f)
                    drawCircle(col.copy(alpha = alpha), radius = 5f * (1f - local * 0.6f), center = p)
                }
            }
            LemyStory.Effect.SPARKLE -> seeds.take(30).forEach { (a, b, c, d) ->
                val tw = (sin((t * (2 + c * 3) + d * 10).toDouble()).toFloat() + 1f) / 2f
                val x = a * w; val y = b * h * 0.9f; val s = 4f + 8f * tw
                drawLine(Color.White.copy(alpha = tw * 0.9f), Offset(x - s, y), Offset(x + s, y), strokeWidth = 2.5f)
                drawLine(Color.White.copy(alpha = tw * 0.9f), Offset(x, y - s), Offset(x, y + s), strokeWidth = 2.5f)
            }
            LemyStory.Effect.NONE -> {}
        }
    }
}
