package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import uk.matty77o.leanline.engine.TodayRings

/** Everything the 2.0 Today header shows, so it can be drawn (and screenshot-tested) without the database. */
data class HeroData(
    val eaten: Double, val target: Double, val active: Double, val bonus: Double,
    val carbs: Double, val carbsT: Double, val fat: Double, val fatT: Double,
    val protein: Double, val proteinT: Double,
    val waterMl: Int, val waterT: Int,
    val steps: Int?, val stepsGoal: Int,
    val sugars: Double = 0.0, val sugarsT: Double = 0.0, val satFat: Double = 0.0, val satFatT: Double = 0.0,
    val fibre: Double = 0.0, val fibreT: Double = 0.0, val salt: Double = 0.0, val saltT: Double = 0.0,
    val layout: TodayRings.Layout = TodayRings.DEFAULT
) {
    fun amount(m: TodayRings.Metric) = when (m) {
        TodayRings.Metric.CALORIES -> TodayRings.Amount(eaten, target); TodayRings.Metric.CARBS -> TodayRings.Amount(carbs, carbsT)
        TodayRings.Metric.SUGARS -> TodayRings.Amount(sugars, sugarsT); TodayRings.Metric.FAT -> TodayRings.Amount(fat, fatT)
        TodayRings.Metric.SAT_FAT -> TodayRings.Amount(satFat, satFatT); TodayRings.Metric.SALT -> TodayRings.Amount(salt, saltT)
        TodayRings.Metric.PROTEIN -> TodayRings.Amount(protein, proteinT); TodayRings.Metric.FIBRE -> TodayRings.Amount(fibre, fibreT)
        TodayRings.Metric.WATER -> TodayRings.Amount(waterMl.toDouble(), waterT.toDouble()); TodayRings.Metric.STEPS -> TodayRings.Amount((steps ?: 0).toDouble(), stepsGoal.toDouble())
    }
}

/** The big ring (calories by default, or whatever you've chosen), with two bars underneath. Hold it to change what's shown. */
@Composable
fun CalorieHero(d: HeroData, onCustomise: () -> Unit = {}) {
    val white = Color.White
    val hm = d.layout.hero
    val ha = d.amount(hm)
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).clip(RoundedCornerShape(32.dp)).background(heroBrush())
        .pointerInput(Unit) { detectTapGestures(onLongPress = { onCustomise() }) }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Eaten and active either side of the ring keeps the whole card short enough to see everything on opening.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (hm == TodayRings.Metric.CALORIES) HeroStat("Eaten", f0(d.eaten), Modifier.weight(1f))
                else HeroStat(if (hm.kind == TodayRings.Kind.LIMIT) "${hm.label} eaten" else "${hm.label} so far", TodayRings.fmt(hm, ha.value) + if (hm.unit == "g") " g" else "", Modifier.weight(1f))
                Ring(TodayRings.progress(ha), 176.dp, 15.dp, if (TodayRings.over(hm, ha)) Color(0xFFFFC2A8) else white, track = white.copy(alpha = 0.2f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        uk.matty77o.leanline.ui.FitLine(TodayRings.centre(hm, ha), style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, fontWeight = FontWeight.Bold), color = white, textAlign = TextAlign.Center)
                        Text(TodayRings.caption(hm, ha).let { if (hm.kind == TodayRings.Kind.LIMIT) it else hm.label }, style = MaterialTheme.typography.labelLarge, color = white.copy(alpha = 0.9f))
                        Text(if (hm.kind == TodayRings.Kind.LIMIT) "of ${TodayRings.fmt(hm, ha.target)}" + (if (hm.unit == "g") " g" else "") else TodayRings.caption(hm, ha),
                            style = MaterialTheme.typography.labelSmall, color = white.copy(alpha = 0.7f))
                    }
                }
                if (hm == TodayRings.Metric.CALORIES) HeroStat("Active", f0(d.active), Modifier.weight(1f))
                else HeroStat(if (d.eaten > d.target) "kcal over" else "kcal left", f0(kotlin.math.abs(d.target - d.eaten)), Modifier.weight(1f))
            }
            if (d.bonus > 0.5) Text("+${f0(d.bonus)} kcal added for today's extra activity", style = MaterialTheme.typography.labelMedium, color = white,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(white.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 5.dp))
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                d.layout.bars.forEach { m -> val a = d.amount(m)
                    Column(Modifier.weight(1f)) {
                        Text(m.label, style = MaterialTheme.typography.labelMedium, color = white.copy(alpha = 0.85f))
                        Spacer(Modifier.height(6.dp))
                        uk.matty77o.leanline.ui.Bar(TodayRings.progress(a), if (TodayRings.over(m, a)) Color(0xFFFFC2A8) else white, track = white.copy(alpha = 0.25f), height = 6.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(if (m == TodayRings.Metric.WATER) "${TodayRings.centre(m, a)} / ${TodayRings.caption(m, a).removePrefix("of ")}"
                            else "${TodayRings.fmt(m, a.value)} / ${TodayRings.fmt(m, a.target)} ${m.unit}".trim(), style = MaterialTheme.typography.labelMedium, color = white)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, v: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    uk.matty77o.leanline.ui.FitLine(v, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
    Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
}

/** Three small rings under the hero (protein, water and steps by default). Hold one to change them. */
@Composable
fun DailyRings(d: HeroData, onWater: () -> Unit, onSteps: () -> Unit, onCustomise: () -> Unit = {}) = AppCard(padding = 12.dp) {
    val colours = mapOf(TodayRings.Metric.PROTEIN to OneUi.Purple, TodayRings.Metric.WATER to OneUi.Teal, TodayRings.Metric.STEPS to OneUi.Orange,
        TodayRings.Metric.CALORIES to OneUi.Blue, TodayRings.Metric.CARBS to OneUi.Amber, TodayRings.Metric.SUGARS to OneUi.Red,
        TodayRings.Metric.FAT to OneUi.Amber, TodayRings.Metric.SAT_FAT to OneUi.Orange, TodayRings.Metric.FIBRE to OneUi.Green, TodayRings.Metric.SALT to OneUi.Teal)
    Row(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onLongPress = { onCustomise() }) }, horizontalArrangement = Arrangement.SpaceEvenly) {
        d.layout.rings.forEach { m -> val a = d.amount(m)
            val sub = when (m) { TodayRings.Metric.WATER -> TodayRings.caption(m, a) + " · tap +250"
                else -> if (m.kind == TodayRings.Kind.LIMIT) "${if (TodayRings.over(m, a)) "over" else "left"} of ${TodayRings.fmt(m, a.target)} ${m.unit}".trim() else TodayRings.caption(m, a) }
            MiniRing(m.label, TodayRings.progress(a), if (TodayRings.over(m, a)) OneUi.Red else colours[m] ?: OneUi.Blue, TodayRings.centre(m, a), sub,
                when (m) { TodayRings.Metric.WATER -> onWater; TodayRings.Metric.STEPS -> onSteps; else -> null })
        }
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
