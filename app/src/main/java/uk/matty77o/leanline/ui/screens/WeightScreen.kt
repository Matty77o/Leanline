package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.ChartSeries
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.Legend
import uk.matty77o.leanline.ui.LineChart
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.ScreenHeader
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.signedKg
import uk.matty77o.leanline.ui.toDoubleUk

@Composable
fun WeightScreen(vm: AppViewModel, m: DashboardModel) {
    val haptic = LocalHapticFeedback.current
    val weights by vm.weights.collectAsState()
    var kg by remember { mutableStateOf("") }
    var bf by remember { mutableStateOf("") }
    var range by remember { mutableIntStateOf(1) }
    val days = listOf(30, 90, 365, 100000)[range]
    val today = Dates.today()

    LazyColumn {
        item { ScreenHeader("Weight", "Trend ${f2(m.trendKg)} kg · ${f2(m.remainingKg)} kg to ${f1(m.profile.targetWeightKg)} kg") }
        item {
            OCard {
                CardTitle("Log a weigh-in", Dates.uk(today))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Weight", kg, { kg = it }, Modifier.weight(1f), suffix = "kg")
                    NumField("Body fat (optional)", bf, { bf = it }, Modifier.weight(1f), suffix = "%")
                }
                val v = kg.toDoubleUk()
                val bfv = bf.toDoubleUk()
                val valid = v != null && v in 30.0..300.0 && (bf.isBlank() || (bfv != null && bfv in 3.0..70.0))
                Button(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.addWeight(v!!, bfv, today); kg = ""; bf = ""
                }, enabled = valid, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Save weigh-in") }
                Text("For the most comparable readings, weigh first thing in the morning after the toilet and before eating or drinking.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            OCard {
                CardTitle("Progress")
                PillRow(listOf("30 days", "90 days", "1 year", "All"), range) { range = it }
                Spacer(Modifier.height(12.dp))
                val from = today - days
                val pts = m.trend.filter { it.epochDay >= from }
                val base = (pts.firstOrNull()?.epochDay ?: today).toDouble()
                val forecast = m.prediction.central.curve.map { (d, w) -> (today - base + d) to w }.filter { it.first <= today - base + 120 }
                LineChart(listOf(
                    ChartSeries(pts.map { (it.epochDay - base) to it.actual }, OneUi.Blue.copy(alpha = 0.55f), dots = true),
                    ChartSeries(pts.map { (it.epochDay - base) to it.trend }, OneUi.Blue, width = 5f),
                    ChartSeries(forecast, OneUi.Purple, dashed = true)
                ), target = m.profile.targetWeightKg)
                Legend(listOf("Scale" to OneUi.Blue.copy(alpha = 0.55f), "Trend" to OneUi.Blue, "Forecast" to OneUi.Purple, "Target" to OneUi.Green))
            }
        }
        item {
            OCard {
                CardTitle("What the scales mean")
                m.meaning?.let { w ->
                    KeyValue("Scale reading", "${f2(w.actualKg)} kg", "Measured")
                    KeyValue("Trend weight", "${f2(w.trendKg)} kg", "Calculated: 10 %-per-day smoothing")
                    KeyValue("Lost on the trend", "${f2(w.trendLostKg)} kg", "Since ${Dates.uk(m.profile.startEpochDay)}")
                    KeyValue("of which fat (estimate)", "${f2(w.estFatLostKg)} kg", "Forbes model: the leaner you get, the smaller the fat share", OneUi.Green)
                    KeyValue("of which lean tissue and its water (estimate)", "${f2(w.estLeanLostKg)} kg")
                    KeyValue("Today vs trend", signedKg(w.shortTermKg), "Water, glycogen and food or waste still in the gut. Temporary")
                    w.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
                }
                Expandable("Why the scales jump around") {
                    listOf(
                        "Glycogen: each gram of stored carbohydrate is held with roughly 3 g of water, so a high-carb day can add up to 1-2 kg overnight, and a low-carb day can take it off.",
                        "Salt: extra sodium makes the body hold on to more water for a day or two.",
                        "Gut contents: food and drink not yet digested and passed weigh something too. A bowel movement or a wee changes the scales but isn't fat loss.",
                        "Sweat: exercise in the heat can drop a kilo of water that comes straight back when you drink.",
                        "Fat loss itself is slow and steady: about 7-9 kcal per gram of fat, so even a good deficit is tens of grams a day."
                    ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
        }
        item { Text("History", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp)) }
        items(weights.reversed(), key = { it.id }) { w ->
            var confirm by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${f2(w.kg)} kg" + (w.bodyFatPct?.let { " · ${f1(it)} % fat" } ?: ""), style = MaterialTheme.typography.bodyLarge)
                    Text("${Dates.uk(w.epochDay)} ${Dates.time(w.minuteOfDay)} · ${w.source}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (confirm) TextButton(onClick = { vm.deleteWeight(w) }) { Text("Delete", color = OneUi.Red) }
                else IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
