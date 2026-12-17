package uk.matty77o.leanline.ui.screens


import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import uk.matty77o.leanline.R
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.engine.Basis
import uk.matty77o.leanline.ui.AnimatedNumber
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.ChartSeries
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.EmojiBadge
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.Glucose
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LineChart
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.MacroBar
import uk.matty77o.leanline.ui.MacroMini
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Ring
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.Stat
import uk.matty77o.leanline.ui.Tab
import uk.matty77o.leanline.ui.TabPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.Tile
import uk.matty77o.leanline.ui.TileRow
import uk.matty77o.leanline.ui.emoji
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.heroBrush
import uk.matty77o.leanline.ui.signedKg
import uk.matty77o.leanline.ui.tint

private fun waterLabel(ml: Int): String = if (ml < 1000) "$ml ml" else String.format(java.util.Locale.UK, "%.2f L", ml / 1000.0)

@Composable
fun TodayScreen(m: DashboardModel, vm: AppViewModel) {
    val nav = LocalNav.current
    val order by vm.cardOrder.collectAsState()
    val hidden by vm.hiddenCards.collectAsState()
    val syncing by vm.syncing.collectAsState()
    Box(Modifier.fillMaxSize()) {
        TabPage("Today", "${Dates.friendly(Dates.today())}, ${Dates.uk(Dates.today())}", action = {
            IconButton(onClick = { vm.syncAll(true) }) {
                if (syncing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.Sync, "Sync now")
            }
        }) {
            item { LeanCompanionCard() }
            if (m.profile.usesInsulin || m.alerts.isNotEmpty()) item { Banners(m) }
            order.filter { it !in hidden }.forEach { key ->
                when (key) {
                    "hero" -> item(key = key) { Hero(m) }
                    "tiles" -> item(key = key) { Tiles(m, vm) }
                    "meals" -> item(key = key) { Meals(m, vm) }
                    "glucose" -> if (m.glucose != null) item(key = key) { GlucoseCard(m) }
                    "journey" -> item(key = key) { Journey(m) }
                    "nutrients" -> item(key = key) { Nutrients(m) }
                    "prediction" -> item(key = key) { Prediction(m) }
                }
            }
            item {
                AppCard(onClick = { nav.push(Route.Cravings) }, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Craving a snack?", style = MaterialTheme.typography.titleMedium)
                            Text("Play Snack Match — a quick memory game for a craving moment.", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Text("Play  →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { nav.push(Route.Assistant) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape
        ) {
            Icon(Icons.Rounded.QuestionMark, contentDescription = "Ask Leanline", modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun Banners(m: DashboardModel) = AppCard(padding = 18.dp) {
    if (m.profile.usesInsulin) Expandable("You use insulin: read this before changing carbs") {
        Text("Leanline never gives dosing advice. Less carbohydrate or more activity can change how much insulin you need and raise the risk of hypos, " +
            "so talk to your diabetes team before changing your calorie or carb targets.", style = MaterialTheme.typography.bodyMedium)
    }
    m.alerts.forEach {
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Info, null, tint = OneUi.Orange, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Hero(m: DashboardModel) {
    val left = m.targets.kcal - m.eaten.kcal
    val white = Color.White
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).clip(RoundedCornerShape(32.dp)).background(heroBrush())) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedNumber(m.eaten.kcal, { f0(it) }, MaterialTheme.typography.headlineSmall, white)
                    Text("Eaten", style = MaterialTheme.typography.labelMedium, color = white.copy(alpha = 0.85f))
                }
                Ring(m.eaten.kcal / m.targets.kcal, 168.dp, 13.dp, white, track = white.copy(alpha = 0.22f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedNumber(kotlin.math.abs(left), { f0(it) }, MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold), white)
                        Text(if (left >= 0) "kcal left" else "kcal over", style = MaterialTheme.typography.labelLarge, color = white.copy(alpha = 0.9f))
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedNumber(m.activeKcal, { f0(it) }, MaterialTheme.typography.headlineSmall, white)
                    Text("Active", style = MaterialTheme.typography.labelMedium, color = white.copy(alpha = 0.85f))
                }
            }
            if (m.activityBonusKcal > 0.5) {
                Spacer(Modifier.height(14.dp))
                Text("+${f0(m.activityBonusKcal)} kcal added for today's extra activity", style = MaterialTheme.typography.labelMedium, color = white,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).background(white.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 6.dp))
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MacroMini("Carbs", m.eaten.carbs, m.targets.carbs, white, white, Modifier.weight(1f))
                MacroMini("Protein", m.eaten.protein, m.targets.protein, white, white, Modifier.weight(1f))
                MacroMini("Fat", m.eaten.fat, m.targets.fat, white, white, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tiles(m: DashboardModel, vm: AppViewModel) {
    val nav = LocalNav.current
    val haptic = LocalHapticFeedback.current
    val hc by vm.hcStatus.collectAsState()
    val connected = (hc?.granted?.isNotEmpty() == true)
    val goalDays = m.prediction.central.daysToTarget
    var editDay by remember { mutableStateOf(false) }
    var logWeight by remember { mutableStateOf(false) }
    if (editDay) StepsSleepDialog(vm, m.day, Dates.today()) { editDay = false }
    if (logWeight) LogWeightDialog(onDismiss = { logWeight = false }) { kg, bf -> vm.addWeight(kg, bf, Dates.today()); logWeight = false; vm.message.value = "Weigh-in saved" }
    TileRow {
        Tile(Icons.Rounded.MonitorWeight, OneUi.Blue, "Weight", "${f1(m.trendKg)} kg",
            "${signedKg(-m.lostKg)} since start · tap to log", Modifier.weight(1f)) { logWeight = true }
        Tile(Icons.Rounded.Flag, OneUi.Green, "${f0(m.profile.targetWeightKg)} kg goal",
            goalDays?.let { Dates.uk(Dates.today() + it) } ?: "-", goalDays?.let { "~${f0(it / 7.0)} weeks · ${f2(m.prediction.weeklyLossKg)} kg/wk" } ?: "not on current trend",
            Modifier.weight(1f)) { nav.home(Tab.PROGRESS) }
    }
    TileRow {
        Tile(Icons.AutoMirrored.Rounded.DirectionsWalk, OneUi.Orange, "Steps", m.day?.steps?.let { f0(it.toDouble()) } ?: "-",
            m.day?.stepsSource?.let { "from $it" } ?: "tap to enter", Modifier.weight(1f)) { editDay = true }
        Tile(Icons.Rounded.Bedtime, OneUi.Purple, "Sleep", m.day?.sleepHours?.let { "${f1(it)} h" } ?: "-",
            m.day?.sleepSource?.let { "from $it" } ?: "set up automatic phone tracking", Modifier.weight(1f)) { nav.push(Route.Reminders) }
    }
    TileRow {
        val water = m.day?.totalWaterMl ?: 0
        val wt = vm.water.collectAsState().value.targetMl
        Tile(Icons.Rounded.WaterDrop, OneUi.Teal, "Water", waterLabel(water), "of ${waterLabel(wt)}", Modifier.weight(1f), extra = {
            Row(Modifier.padding(top = 10.dp)) {
                Text("+ 250 ml", style = MaterialTheme.typography.labelLarge, color = OneUi.Teal,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(OneUi.Teal.copy(alpha = 0.14f)).clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.addWater(250)
                    }.padding(horizontal = 12.dp, vertical = 7.dp))
            }
        })
        val g = m.glucose
        when {
            g != null -> Tile(Icons.Rounded.Bloodtype, OneUi.Red, "Glucose", "${f1(g.latest.mmol)} ${Glucose.arrow(g.latest.direction)}",
                "mmol/L · ${g.minutesAgo} min ago", Modifier.weight(1f))
            !connected -> Tile(Icons.Rounded.HealthAndSafety, OneUi.Blue, "Health Connect", "Connect", "steps, sleep, workouts, weight", Modifier.weight(1f)) {
                nav.push(Route.Connections)
            }
            else -> Tile(Icons.Rounded.HealthAndSafety, OneUi.Green, "Health Connect", "Connected",
                hc?.lastSyncMs?.takeIf { it > 0 }?.let { "synced ${Dates.ago(it)}" } ?: "waiting for first sync",
                Modifier.weight(1f)) { nav.push(Route.Connections) }
        }
    }
}

@Composable
private fun Meals(m: DashboardModel, vm: AppViewModel) {
    val nav = LocalNav.current
    val logs by vm.todayLogsState.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    AppCard(padding = 8.dp) {
        m.meals.forEachIndexed { i, b ->
            val items = logs.filter { it.meal == b.meal.name }
            val isOpen = open == b.meal.name
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { open = if (isOpen) null else b.meal.name }
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                EmojiBadge(b.meal.emoji, b.meal.tint)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.meal.label, style = MaterialTheme.typography.titleMedium)
                    Text(if (b.eaten.kcal > 0) "${f0(b.eaten.kcal)} of ${f0(b.adjusted.kcal)} kcal · ${items.size} item${if (items.size == 1) "" else "s"}"
                        else "Suggested ${f0(b.adjusted.kcal)} kcal", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable {
                    nav.push(Route.AddFood(b.meal, Dates.today()))
                }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add to ${b.meal.label}", tint = Color.White) }
            }
            androidx.compose.animation.AnimatedVisibility(isOpen) {
                Column(Modifier.padding(start = 72.dp, end = 18.dp, bottom = 10.dp)) {
                    if (items.isEmpty()) Text("Nothing logged yet. Tap + to add.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    items.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("${f0(l.grams)} g · ${Dates.time(l.minuteOfDay)}", style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
            if (i < m.meals.size - 1) HorizontalDivider(Modifier.padding(start = 72.dp, end = 14.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun GlucoseCard(m: DashboardModel) {
    val g = m.glucose ?: return
    AppCard {
        CardTitle("Glucose", "Nightscout · display only", Icons.Rounded.Bloodtype, OneUi.Red)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(f1(g.latest.mmol), style = MaterialTheme.typography.displaySmall)
            Text(" mmol/L ${Glucose.arrow(g.latest.direction)}", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
            Spacer(Modifier.weight(1f))
            Text("${g.minutesAgo} min ago", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        Row(Modifier.padding(top = 12.dp)) {
            Stat("Today's average", g.avgToday?.let { "${f1(it)} mmol/L" } ?: "-", Modifier.weight(1f))
            Stat("Time in range (3.9-10)", g.tirPct?.let { "${f0(it)} %" } ?: "-", Modifier.weight(1f))
        }
        if (g.today.size > 1) {
            val start = g.today.first().epochMs
            Spacer(Modifier.height(12.dp))
            LineChart(listOf(ChartSeries(g.today.map { (it.epochMs - start) / 3_600_000.0 to it.mmol }, OneUi.Red)), null,
                height = 140.dp, band = Glucose.LOW to Glucose.HIGH, unit = "mmol/L")
        }
        Note("Shown alongside your meals for context only. Leanline doesn't give insulin or treatment advice.")
    }
}

@Composable
private fun Journey(m: DashboardModel) = AppCard {
    CardTitle("Journey to ${f0(m.profile.targetWeightKg)} kg", "${f0(m.journeyPct * 100)} %")
    Row(verticalAlignment = Alignment.Bottom) {
        Text(f2(m.lostKg), style = MaterialTheme.typography.displaySmall, color = OneUi.Green)
        Text(" kg lost", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
    }
    Spacer(Modifier.height(14.dp))
    uk.matty77o.leanline.ui.Bar(m.journeyPct, OneUi.Green, height = 12.dp)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("${f1(m.profile.startWeightKg)} kg", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.weight(1f))
        Text("${f2(m.remainingKg)} kg to go", style = MaterialTheme.typography.labelMedium, color = Muted)
        Spacer(Modifier.weight(1f))
        Text("${f1(m.profile.targetWeightKg)} kg", style = MaterialTheme.typography.labelMedium, color = Muted)
    }
    Spacer(Modifier.height(10.dp))
    Expandable("What your weight is made of") {
        KeyValue("Scale reading", "${f2(m.latestKg)} kg", "Measured")
        KeyValue("Trend weight", "${f2(m.trendKg)} kg", "Daily noise smoothed out")
        m.meaning?.let { w ->
            KeyValue("Fat lost (estimate)", "${f2(w.estFatLostKg)} kg", "Body-composition model, not a measurement", OneUi.Green)
            KeyValue("Water / food today", signedKg(w.shortTermKg), "Temporary, not fat")
            w.notes.forEach { Note(it) }
        }
    }
}

@Composable
private fun Nutrients(m: DashboardModel) = AppCard {
    val t = m.targets; val e = m.eaten
    CardTitle("Nutrients")
    MacroBar("Saturates", e.satFat, t.satFat, "g", OneUi.Orange, limit = true, dp = 1)
    MacroBar("Sugars", e.sugars, t.sugars, "g", OneUi.Pink, limit = true)
    MacroBar("Fibre", e.fibre, t.fibre, "g", OneUi.Green, dp = 1)
    MacroBar("Salt", e.salt, t.salt, "g", OneUi.Purple, limit = true, dp = 1)
    Spacer(Modifier.height(6.dp))
    Expandable("Where today's energy goes") {
        m.expenditure.components.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(c.label, style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Tag(c.basis.label, when (c.basis) { Basis.MEASURED -> OneUi.Green; Basis.ESTIMATED -> OneUi.Blue; Basis.INCLUDED -> OneUi.Purple; Basis.EXCLUDED -> OneUi.Orange })
                    }
                    Text(c.note, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Text((if (c.addsToTotal) "" else "(") + f0(c.kcal) + (if (c.addsToTotal) "" else ")"), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        KeyValue("Estimated total today", "${f0(m.expenditure.total)} kcal")
        m.day?.hcTotalKcal?.let { KeyValue("Samsung Health / device says", "${f0(it)} kcal", "Shown for comparison, not used in the total") }
        Note("Bracketed figures are shown but not added, so nothing is counted twice. These estimates are typically within ±10-15 %.")
    }
    Expandable("How today's budget is set") {
        KeyValue("Maintenance (estimated)", "${f0(t.maintenanceKcal)} kcal")
        KeyValue("Planned deficit", "−${f0(t.deficitKcal)} kcal", "≈ ${f2(t.plannedKgPerWeek)} kg a week")
        KeyValue("Typical-day budget", "${f0(m.baseKcal)} kcal")
        if (m.activityBonusKcal > 0.5) KeyValue("Extra activity today", "+${f0(m.activityBonusKcal)} kcal", "More steps or workouts than your plan assumes")
        KeyValue("Today's budget", "${f0(t.kcal)} kcal")
        t.notes.forEach { Note(it) }
    }
}

@Composable
private fun Prediction(m: DashboardModel) = AppCard {
    val p = m.prediction
    CardTitle("When you'll reach ${f0(m.profile.targetWeightKg)} kg")
    Text(p.central.daysToTarget?.let { Dates.uk(Dates.today() + it) } ?: "Not on current trend", style = MaterialTheme.typography.headlineMedium, color = OneUi.Blue)
    Text(p.central.daysToTarget?.let { "About ${f0(it / 7.0)} weeks away" } ?: "Weight isn't trending down at the moment", style = MaterialTheme.typography.bodyLarge, color = Muted)
    Row(Modifier.padding(top = 18.dp)) {
        Stat("per week", "${f2(p.weeklyLossKg)} kg", Modifier.weight(1f))
        Stat("per month", "${f2(p.monthlyLossKg)} kg", Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    KeyValue("Conservative", p.conservative.daysToTarget?.let { Dates.uk(Dates.today() + it) } ?: "-")
    KeyValue("Best case", p.best.daysToTarget?.let { Dates.uk(Dates.today() + it) } ?: "-")
    Expandable("Why this date") {
        Note("Based on ${p.basis}.")
        p.explanation.forEach { Note("• $it") }
    }
}

@Composable
private fun LeanCompanionCard() {
    val nav = LocalNav.current
    AppCard(onClick = { nav.push(Route.Companion) }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.lean_mascot), contentDescription = "Lean the Leopard", modifier = Modifier.size(82.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Lean the Leopard 🐆", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("“Ready for today's little adventure?”", style = MaterialTheme.typography.bodyMedium)
                Text("Tap to visit your companion · quests · outfits", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
