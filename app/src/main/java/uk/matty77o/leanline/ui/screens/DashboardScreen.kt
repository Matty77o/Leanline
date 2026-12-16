package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Basis
import uk.matty77o.leanline.engine.Scenario
import uk.matty77o.leanline.ui.AnimatedNumber
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.MacroBar
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Ring
import uk.matty77o.leanline.ui.ScreenHeader
import uk.matty77o.leanline.ui.Stat
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.signedKg

@Composable
fun DashboardScreen(m: DashboardModel, order: List<String>, hidden: Set<String>, vm: AppViewModel) {
    val left = m.targets.kcal - m.eaten.kcal
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            ScreenHeader("Leanline", "${Dates.friendly(Dates.today())} · ${if (left >= 0) "${f0(left)} kcal left" else "${f0(-left)} kcal over"}")
        }
        if (m.alerts.isNotEmpty()) item { AlertsCard(m.alerts) }
        if (m.profile.usesInsulin) item { InsulinNote() }
        items(order.filter { it !in hidden }) { key ->
            when (key) {
                "journey" -> JourneyCard(m)
                "energy" -> EnergyCard(m)
                "macros" -> MacrosCard(m)
                "meals" -> MealsCard(m)
                "prediction" -> PredictionCard(m)
                "activity" -> ActivityCard(m, vm)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AlertsCard(alerts: List<String>) = OCard {
    CardTitle("Worth a look")
    alerts.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
}

@Composable
private fun InsulinNote() = OCard {
    Text("You use insulin", style = MaterialTheme.typography.titleMedium, color = OneUi.Orange)
    Text("Leanline never gives dosing advice. Before you cut carbs or change your calorie target, talk it through with your diabetes team. " +
        "Less carbohydrate and more activity can change your insulin needs and raise the risk of hypos.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun JourneyCard(m: DashboardModel) = OCard {
    CardTitle("Journey to ${f1(m.profile.targetWeightKg)} kg", "${f0(m.journeyPct * 100)} %")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ring(m.journeyPct, 132.dp, 14.dp, OneUi.Green) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedNumber(m.trendKg, { f2(it) }, MaterialTheme.typography.headlineSmall)
                Text("trend kg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Lost so far (trend)", "${f2(m.lostKg)} kg", valueColor = OneUi.Green)
            Stat("Still to go", "${f2(m.remainingKg)} kg")
            Stat("Started at", "${f1(m.profile.startWeightKg)} kg", small = Dates.uk(m.profile.startEpochDay))
        }
    }
    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(8.dp))
    KeyValue("1 · Last scale reading", "${f2(m.latestKg)} kg", "Exactly what the scales said")
    KeyValue("2 · Trend weight", "${f2(m.trendKg)} kg", "Smoothed over days, so water and food noise is filtered out")
    m.meaning?.let { w ->
        KeyValue("3 · Estimated fat lost", "${f2(w.estFatLostKg)} kg", "Estimate (Forbes body-composition model), not a measurement", OneUi.Green)
        KeyValue("4 · Short-term water / food", signedKg(w.shortTermKg), "Today's reading minus trend. Temporary, not fat")
    }
    KeyValue("5 · Predicted weight in 4 weeks", m.prediction.central.curve.firstOrNull { it.first >= 28 }?.let { "${f2(it.second)} kg" } ?: "${f2(m.trendKg)} kg",
        "From your current rate. See the prediction card")
    m.meaning?.notes?.firstOrNull()?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun EnergyCard(m: DashboardModel) = OCard {
    CardTitle("Today's energy", "target ${f0(m.targets.kcal)} kcal")
    val deficit = -m.balanceKcal
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ring(m.eaten.kcal / m.targets.kcal, 132.dp, 14.dp, if (m.eaten.kcal > m.targets.kcal) OneUi.Red else OneUi.Blue) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedNumber(m.eaten.kcal, { f0(it) }, MaterialTheme.typography.headlineSmall)
                Text("eaten kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Remaining", "${f0(m.targets.kcal - m.eaten.kcal)} kcal")
            Stat("Body is using (est.)", "${f0(m.expenditure.total)} kcal", small = "whole-day estimate")
            Stat(if (deficit >= 0) "Estimated deficit" else "Estimated surplus", "${f0(kotlin.math.abs(deficit))} kcal",
                valueColor = if (deficit >= 0) OneUi.Green else OneUi.Orange)
        }
    }
    Expandable("Where the energy goes") {
        m.expenditure.components.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.label, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(6.dp))
                        Tag(c.basis.label, when (c.basis) {
                            Basis.MEASURED -> OneUi.Green; Basis.ESTIMATED -> OneUi.Blue; Basis.INCLUDED -> OneUi.Purple; Basis.EXCLUDED -> OneUi.Orange
                        })
                    }
                    Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text((if (c.addsToTotal) "" else "(") + f2(c.kcal) + (if (c.addsToTotal) "" else ")"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(vertical = 6.dp))
        KeyValue("Total expenditure", "${f2(m.expenditure.total)} kcal")
        Text("Figures in brackets are shown for information and aren't added, so nothing is counted twice. Two decimal places is arithmetic " +
            "precision only. Real-world accuracy of these estimates is roughly ±10-15 %.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Expandable("How today's target was set") {
        KeyValue("Estimated maintenance", "${f0(m.targets.maintenanceKcal)} kcal")
        KeyValue("Planned deficit", "${f0(m.targets.deficitKcal)} kcal/day", "≈ ${f2(m.targets.plannedKgPerWeek)} kg/week at your current body composition")
        KeyValue("Exercise in the plan", "from ${m.weeklyExerciseSource}", "Already built into the target, so you don't eat it back as well")
        m.targets.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

@Composable
private fun MacrosCard(m: DashboardModel) = OCard {
    val t = m.targets; val e = m.eaten
    CardTitle("Nutrients today")
    MacroBar("Protein", e.protein, t.protein, "g", OneUi.Blue)
    MacroBar("Fat", e.fat, t.fat, "g", OneUi.Amber, limit = true)
    MacroBar("of which saturates", e.satFat, t.satFat, "g", OneUi.Orange, limit = true, dp = 1)
    MacroBar("Carbohydrate", e.carbs, t.carbs, "g", OneUi.Teal)
    MacroBar("of which sugars", e.sugars, t.sugars, "g", OneUi.Pink, limit = true)
    MacroBar("Fibre", e.fibre, t.fibre, "g", OneUi.Green, dp = 1)
    MacroBar("Salt", e.salt, t.salt, "g", OneUi.Purple, limit = true, dp = 1)
    Text("Target split: protein ${f0(t.pct(t.protein * 4))} % · fat ${f0(t.pct(t.fat * 9))} % · carbs ${f0(t.pct(t.carbs * 4))} % · fibre ${f0(t.pct(t.fibre * 2))} % of energy",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun MealsCard(m: DashboardModel) = OCard {
    CardTitle("Meals", "adjusts as you eat")
    m.meals.forEach { b ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(b.meal.label, style = MaterialTheme.typography.titleMedium)
                Text("P ${f0(b.adjusted.protein)} g · F ${f0(b.adjusted.fat)} g · C ${f0(b.adjusted.carbs)} g · S ${f0(b.adjusted.sugars)} g",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (kotlin.math.abs(b.adjusted.kcal - b.planned.kcal) > 1)
                    Text("Planned ${f0(b.planned.kcal)} kcal, adjusted for what you've eaten", style = MaterialTheme.typography.labelSmall, color = OneUi.Blue)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${f0(b.eaten.kcal)} / ${f0(b.adjusted.kcal)}", style = MaterialTheme.typography.titleMedium)
                Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text("Going over on one meal isn't failing the day. What's left gets shared across your remaining meals.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun dateIn(days: Int?): String = days?.let { Dates.uk(Dates.today() + it) } ?: "Not on current trend"

@Composable
private fun ScenarioRow(s: Scenario) {
    KeyValue(s.label, dateIn(s.daysToTarget),
        "${f2(s.startKgPerWeek)} kg/week now" + (s.daysToTarget?.let { " · ~${f0(it / 7.0)} weeks" } ?: ""))
}

@Composable
private fun PredictionCard(m: DashboardModel) = OCard {
    val p = m.prediction
    CardTitle("Reaching ${f1(m.profile.targetWeightKg)} kg")
    Text(dateIn(p.central.daysToTarget), style = MaterialTheme.typography.headlineMedium, color = OneUi.Blue)
    Text(p.central.daysToTarget?.let { "About ${f0(it / 7.0)} weeks away" } ?: "At the current rate the target isn't being approached",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth()) {
        Stat("Expected / week", "${f2(p.weeklyLossKg)} kg", Modifier.weight(1f))
        Stat("Expected / month", "${f2(p.monthlyLossKg)} kg", Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    ScenarioRow(p.conservative); ScenarioRow(p.best)
    Expandable("Why this prediction") {
        Text("Based on ${p.basis}.", style = MaterialTheme.typography.bodySmall)
        p.explanation.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
        Text("This predicts trend (scale) weight. The share that's fat is estimated separately on the journey card.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActivityCard(m: DashboardModel, vm: AppViewModel) = OCard {
    val haptic = LocalHapticFeedback.current
    CardTitle("Activity, sleep and water")
    Row(Modifier.fillMaxWidth()) {
        Stat("Steps", m.day?.steps?.let { f0(it.toDouble()) } ?: "-", Modifier.weight(1f), small = if (m.day?.steps == null) "not entered" else null)
        Stat("Sleep", m.day?.sleepHours?.let { "${f1(it)} h" } ?: "-", Modifier.weight(1f))
        Stat("Water", "${f0((m.day?.waterMl ?: 0).toDouble())} ml", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(250, 500).forEach { ml ->
            TextButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.updateDay(Dates.today()) { it.copy(waterMl = it.waterMl + ml) }
            }) { Text("+$ml ml water") }
        }
    }
    m.day?.sleepHours?.let {
        Text("Sleep uses about ${f0(m.expenditure.kcalOf("During sleep"))} kcal. That's already inside resting metabolism, so it isn't added again.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
