package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.ui.AnimatedNumber
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.MacroMini
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Ring
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.heroBrush

/** Everything the 2.0 Today header shows, so it can be drawn (and screenshot-tested) without the database. */
data class HeroData(
    val eaten: Double, val target: Double, val active: Double, val bonus: Double,
    val carbs: Double, val carbsT: Double, val fat: Double, val fatT: Double,
    val protein: Double, val proteinT: Double,
    val waterMl: Int, val waterT: Int,
    val steps: Int?, val stepsGoal: Int
)

/** The big calorie ring: calories left in the middle, eaten and active either side, carbs and fat underneath. */
@Composable
fun CalorieHero(d: HeroData) {
    val left = d.target - d.eaten
    val white = Color.White
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).clip(RoundedCornerShape(32.dp)).background(heroBrush())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Eaten and active either side of the ring keeps the whole card short enough to see everything on opening.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeroStat("Eaten", d.eaten, Modifier.weight(1f))
                Ring(d.eaten / d.target.coerceAtLeast(1.0), 176.dp, 15.dp, if (left >= 0) white else Color(0xFFFFC2A8), track = white.copy(alpha = 0.2f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedNumber(kotlin.math.abs(left), { f0(it) }, MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, fontWeight = FontWeight.Bold), white)
                        Text(if (left >= 0) "kcal left" else "kcal over", style = MaterialTheme.typography.labelLarge, color = white.copy(alpha = 0.9f))
                        Text("of ${f0(d.target)}", style = MaterialTheme.typography.labelSmall, color = white.copy(alpha = 0.7f))
                    }
                }
                HeroStat("Active", d.active, Modifier.weight(1f))
            }
            if (d.bonus > 0.5) Text("+${f0(d.bonus)} kcal added for today's extra activity", style = MaterialTheme.typography.labelMedium, color = white,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(white.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 5.dp))
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MacroMini("Carbs", d.carbs, d.carbsT, white, white, Modifier.weight(1f))
                MacroMini("Fat", d.fat, d.fatT, white, white, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, v: Double, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    AnimatedNumber(v, { f0(it) }, MaterialTheme.typography.headlineSmall, Color.White)
    Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
}

/** Three small rings under the hero: protein, water and steps, Samsung Health style. */
@Composable
fun DailyRings(d: HeroData, onWater: () -> Unit, onSteps: () -> Unit) = AppCard(padding = 12.dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        MiniRing("Protein", d.protein / d.proteinT.coerceAtLeast(1.0), OneUi.Purple, f0(d.protein), "of ${f0(d.proteinT)} g", null)
        MiniRing("Water", d.waterMl.toDouble() / d.waterT.coerceAtLeast(1), OneUi.Teal, litres(d.waterMl),
            "of ${litres(d.waterT)} L · tap +250", onWater)
        MiniRing("Steps", (d.steps ?: 0).toDouble() / d.stepsGoal.coerceAtLeast(1), OneUi.Orange, d.steps?.let { f0(it.toDouble()) } ?: "-",
            "of ${f0(d.stepsGoal.toDouble())}", onSteps)
    }
}

@Composable
private fun MiniRing(label: String, p: Double, color: Color, value: String, sub: String, onClick: (() -> Unit)?) {
    Column(Modifier.clip(RoundedCornerShape(20.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(p, 70.dp, 8.dp, color, track = color.copy(alpha = 0.16f)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

/** Litres exactly, to the 250 ml steps you log in: 1.75, 1.5, 2, 0.25 (never rounded to 1.8). */
internal fun litres(ml: Int): String = java.math.BigDecimal(ml).divide(java.math.BigDecimal(1000)).stripTrailingZeros().toPlainString()
