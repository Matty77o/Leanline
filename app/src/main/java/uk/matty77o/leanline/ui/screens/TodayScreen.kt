package uk.matty77o.leanline.ui.screens

import uk.matty77o.leanline.setup.AppSetup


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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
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

/** Simple Today: just the basics (rings, meals, glucose if you use it), with the rest a tap away. On by default. */
object TodayPrefs {
    private fun p(ctx: android.content.Context) = ctx.getSharedPreferences("today_layout", android.content.Context.MODE_PRIVATE)
    fun simple(ctx: android.content.Context) = p(ctx).getBoolean("simple", true)
    fun setSimple(ctx: android.content.Context, on: Boolean) = p(ctx).edit().putBoolean("simple", on).apply()
}

private fun waterLabel(ml: Int): String = uk.matty77o.leanline.engine.Fluid.label(ml)

@Composable
fun TodayScreen(m: DashboardModel, vm: AppViewModel) {
    val guarded = uk.matty77o.leanline.engine.Safeguards.on(androidx.compose.ui.platform.LocalContext.current)
    val nav = LocalNav.current
    val order by vm.cardOrder.collectAsState()
    val hidden by vm.hiddenCards.collectAsState()
    val ctxToday = androidx.compose.ui.platform.LocalContext.current
    val simpleOn = remember { TodayPrefs.simple(ctxToday) }
    var showMore by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val simple = simpleOn && !showMore
    val ctxSetup = androidx.compose.ui.platform.LocalContext.current
    val syncing by vm.syncing.collectAsState()
    val seizureEvents by vm.seizureEvents.collectAsState()
    var safetyNow by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { vm.refreshSeizureSafety(); safetyNow = System.currentTimeMillis(); kotlinx.coroutines.delay(30_000L) } }
    val seizureEnd by vm.seizureRestrictionEndMs.collectAsState()
    val exercisePaused = safetyNow < seizureEnd
    val breakEnd by vm.breakEndMs.collectAsState()
    val onBreak = safetyNow < breakEnd && !exercisePaused
    val rewardsState by vm.rewards.collectAsState()
    LaunchedEffect(m.day?.steps, m.baseKcal, safetyNow, m.feastRecovery) { vm.syncFeastRecovery(m.feastRecovery); vm.refreshMoveTailor(); vm.refreshRewards(m.baseKcal, m.day?.steps ?: 0) }
    val reveals by vm.reveals.collectAsState()
    reveals.firstOrNull()?.let { RevealDialog(vm, it, rewardsState?.tokens.orEmpty()) }
    val breaksLeft = rewardsState?.tokens?.get(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF) ?: vm.tokens(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF)
    var seizureDialog by remember { mutableStateOf(false) }
    if (seizureDialog) SeizureDialog(vm, null) { seizureDialog = false }
    Box(Modifier.fillMaxSize()) {
        TabPage("Today", java.time.LocalDate.ofEpochDay(Dates.today()).let { "${it.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)} ${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)}" },
            compact = true, showPlus = true, action = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(end = 6.dp)) {
                uk.matty77o.leanline.ui.HeaderButton(Icons.Rounded.QuestionMark, "Ask ${uk.matty77o.leanline.lemy.LemyName.value}") { nav.push(Route.Assistant) }
                if (syncing) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
                else uk.matty77o.leanline.ui.HeaderButton(Icons.Rounded.Sync, "Sync now") { vm.syncAll(true) }
            }
        }) {
            // The seizure card (and its "I had a seizure" button) only shows when epilepsy or seizures are in your other
            // health conditions, or while a seizure pause is running.
            val seizureRelevant = m.profile.healthProfile().hasEpilepsy
            if (seizureRelevant || exercisePaused) item(key = "seizure_safety") {
                if (exercisePaused) SeizurePauseCard(vm, seizureEnd, seizureEvents.lastOrNull()) { seizureDialog = true }
                else {
                    // No seizure going on: just the button.
                    uk.matty77o.leanline.ui.TonalPillButton(onClick = { seizureDialog = true },
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = OneUi.Red.copy(alpha = 0.14f), contentColor = OneUi.Red),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(52.dp)) {
                        Text("I had a seizure", style = MaterialTheme.typography.titleMedium) }
                    if (seizureEvents.isNotEmpty() && seizureEnd > 0L && safetyNow >= seizureEnd && safetyNow - seizureEnd < 24 * 3_600_000L)
                        uk.matty77o.leanline.ui.MoreText("Your 48-hour exercise pause has ended. That isn't medical clearance, so check with your doctor or epilepsy nurse if you're unsure.", modifier = Modifier.padding(horizontal = 26.dp, vertical = 2.dp))
                }
            }
            // After a seizure the app drops to a rest mode: no calories, targets, tips, stories or nudges. Just what
            // matters for 48 hours: food (optional), drinks and, with diabetes, glucose and sugars.
            if (uk.matty77o.leanline.engine.FeastDays.on(Dates.today()) == null && uk.matty77o.leanline.engine.FeastDays.on(Dates.today() + 1) != null)
                item(key = "feast") { FeastCard(Dates.today()) }
            m.feastRecovery?.let { r -> if (!exercisePaused && !onBreak) item(key = "feast_recovery") { FeastRecoveryCard(r, m.targets.kcal) } }
            if (onBreak) item(key = "break") { BreakCard(breakEnd) { vm.endBreak() } }
            rewardsState?.forfeit?.takeIf { it.day == Dates.today() && (it.status == uk.matty77o.leanline.engine.Rewards.Status.PENDING || it.status == uk.matty77o.leanline.engine.Rewards.Status.APPLIED) }
                ?.let { f -> if (!exercisePaused && !onBreak) item(key = "forfeit") { ForfeitCard(vm, f, rewardsState?.check ?: uk.matty77o.leanline.engine.Rewards.TaskCheck(steps = m.day?.steps ?: 0), rewardsState?.tokens.orEmpty()) } }
            val feastToday = uk.matty77o.leanline.engine.FeastDays.on(Dates.today())
            if (exercisePaused || onBreak || feastToday != null) {
                item(key = "rest_mode") {
                    if (feastToday != null && !exercisePaused && !onBreak) RestMode(m, vm, nav, "${feastToday.emoji} ${feastToday.name}: unlimited today",
                        "No calories, no targets and no need to log. We'll assume you had a feast (about 1.5× a normal day) and burn it off " +
                            "once the holidays are over. Log things only if you want to.")
                    else RestMode(m, vm, nav)
                }
                if (m.profile.glucoseRelevant() && (m.glucose != null || AppSetup.source(ctxSetup) == AppSetup.GlucoseSource.CAMAPS || uk.matty77o.leanline.net.Nightscout.config(ctxSetup) != null))
                    item(key = "glucose") { GlucoseCard(m, vm) }
            } else {
            // Lemy's tip for this time of day, as a slim banner above everything.
            if (!simple) item(key = "stories") { uk.matty77o.leanline.insights.StoryCircles() }
            if (!simple) item(key = "lemy_tip") { LemyTipBanner() }
            // The ring and rings come first so they're all on screen as soon as the app opens; notices go just below.
            if ("hero" in hidden && m.alerts.isNotEmpty()) item { Banners(m) }
            // Sugar-and-sleep focus: glucose straight under the rings, then the sleep coach. Weight focus keeps your own order.
            // Sleep coach: only from 9pm (until 4am), just under the weight and sleep tiles.
            val nowMin = Dates.nowMinute()
            val sleepTime = nowMin >= 21 * 60 || nowMin < 4 * 60
            val sleepCoach = uk.matty77o.leanline.setup.AppSetup.sleepFirst(ctxSetup) || uk.matty77o.leanline.sleep.SleepCoachPrefs.plan(ctxSetup) != null
            val shown = order.filter { it !in hidden && (!simple || it in setOf("hero", "meals", "glucose")) }.let { o ->
                val withSleep = if (sleepCoach && sleepTime) o.toMutableList().apply {
                    val at = indexOf("tiles").takeIf { it >= 0 } ?: indexOf("hero"); add(at + 1, "sleep") } else o
                if (uk.matty77o.leanline.setup.AppSetup.glucoseFirst(ctxSetup) && "glucose" in withSleep)
                    withSleep.toMutableList().apply { remove("glucose"); add(indexOf("hero") + 1, "glucose") } else withSleep
            }
            shown.forEach { key ->
                when (key) {
                    "hero" -> item(key = key) {
                        val haptic = LocalHapticFeedback.current
                        val d = heroData(m, vm)
                        CalorieHero(d) { nav.push(Route.Layout) }
                        DailyRings(d, onWater = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.addWater(250); vm.message.value = "Added 250 ml of water"
                        }, onSteps = { nav.home(Tab.MOVE) }, onCustomise = { nav.push(Route.Layout) })
                        if (m.alerts.isNotEmpty()) Banners(m)
                    }
                    "tiles" -> item(key = key) { Tiles(m, vm) }
                    "meals" -> item(key = key) { Meals(m, vm) }
                    "glucose" -> if (m.profile.glucoseRelevant() && (m.glucose != null || AppSetup.source(ctxSetup) == AppSetup.GlucoseSource.CAMAPS || uk.matty77o.leanline.net.Nightscout.config(ctxSetup) != null))
                        item(key = key) { GlucoseCard(m, vm) }
                    "sleep" -> item(key = key) { SleepCoachCard() }
                    "journey" -> item(key = key) { Journey(m) }
                    "nutrients" -> item(key = key) { Nutrients(m) }
                    "prediction" -> item(key = key) { Prediction(m) }
                }
            }
            // LemyPoints: fewer points for your calories.
            if (!simple) item(key = "lemypoints") {
                val tl by vm.todayLogsState.collectAsState()
                LemyPointsToday(vm, tl, m.targets.kcal) { nav.push(Route.LemyPoints) }
            }
            // Caffeine, alcohol and 5 A Day from what's logged (NHS figures).
            if (simple) item(key = "more") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { showMore = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                    Text("Show more: insights, extras and rewards") }
                Text("Simple Today is on. Change it in Today screen layout.", style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (!simple) item(key = "extras") { ExtrasCard(vm) }
            m.profile.healthProfile().let { hp -> hp.mealTiming.windowHours?.let { hrs ->
                // No fasting timer for under-18s or eating-disorder history, even if a window was set before.
                if (!guarded) item(key = "window") { FastingCard(vm, hp.eatingWindowStart, hrs, hp.mealTiming.label) }
            } }
            // Need a day off? 24 hours with no exercise, alarms or calorie logging.
            if (!simple) item(key = "rewards") { RewardsStrip(rewardsState?.tokens ?: mapOf(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF to breaksLeft)) }
            if (!simple) item(key = "take_break") { TakeBreakButton(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), breaksLeft) { vm.startBreak() } }
            }
        }
    }
}

/** Rest mode after a seizure: logging is optional, nothing counts calories or sets targets. */
@Composable
private fun RestMode(m: DashboardModel, vm: AppViewModel, nav: uk.matty77o.leanline.ui.Nav, title: String = "Rest mode",
                     text: String = "No calories, targets or reminders to do things until the pause ends. Log food and drinks only if you want to.") {
    val water by vm.water.collectAsState()
    val haptic = LocalHapticFeedback.current
    AppCard(padding = 18.dp) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text,
            style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(14.dp))
        val ml = m.day?.totalWaterMl ?: 0
        Text("💧 Drinks today: ${uk.matty77o.leanline.engine.Fluid.label(ml)}", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            uk.matty77o.leanline.ui.PillButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.addWater(250); vm.message.value = "Added 250 ml" },
                modifier = Modifier.weight(1f)) { Text("+250 ml") }
            uk.matty77o.leanline.ui.TonalPillButton(onClick = { nav.push(Route.AddFood(uk.matty77o.leanline.engine.Meal.SNACKS, Dates.today())) }, modifier = Modifier.weight(1f)) { Text("Log food") }
        }
        if (m.profile.glucoseRelevant()) {
            Spacer(Modifier.height(14.dp))
            Text("🍬 Sugars today: ${f0(m.eaten.sugars)} g", style = MaterialTheme.typography.titleMedium)
            Text("Only what you've logged. Treat lows as your diabetes team has told you.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

/** Caffeine, alcohol units and 5 A Day for today. Tap for food insights. */
@Composable
private fun ExtrasCard(vm: AppViewModel) {
    val nav = LocalNav.current
    val e by vm.extras.collectAsState()
    val x = e ?: return
    val minor = uk.matty77o.leanline.engine.Safeguards.minor(androidx.compose.ui.platform.LocalContext.current)
    AppCard(onClick = { nav.push(Route.FoodInsights) }, padding = 16.dp) {
        Row(Modifier.fillMaxWidth()) {
            @Composable fun cell(emoji: String, value: String, sub: String, over: Boolean, mod: Modifier) = Column(mod, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emoji, fontSize = 22.sp)
                uk.matty77o.leanline.ui.FitLine(value, style = MaterialTheme.typography.titleMedium, color = if (over) OneUi.Orange else MaterialTheme.colorScheme.onSurface)
                uk.matty77o.leanline.ui.FitLine(sub, style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            cell("☕", (if (x.today.caffeineAtLeast) "≥" else "") + f0(x.today.caffeineMg) + " mg", if (minor) "caffeine today" else "caffeine · guide 400",
                !minor && x.today.caffeineMg > uk.matty77o.leanline.engine.DailyExtras.CAFFEINE_GUIDE_MG, Modifier.weight(1f))
            // No alcohol tracking for under-18s.
            if (!minor) cell("🍷", String.format(java.util.Locale.UK, "%.1f", x.weekUnits) + " units", "this week · guide 14",
                x.weekUnits > uk.matty77o.leanline.engine.DailyExtras.ALCOHOL_WEEK_UNITS, Modifier.weight(1f))
            cell("🥦", String.format(java.util.Locale.UK, "%.1f", x.today.fiveADay).removeSuffix(".0") + " of 5", "5 A Day", false, Modifier.weight(1f))
        }
    }
}

/** Live fasting timer on your eating window. Times only; never a reason to skip meals. */
@Composable
private fun FastingCard(vm: AppViewModel, start: Int, hours: Int, label: String) {
    val nav = LocalNav.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() } }
    val todayLogs by vm.todayLogsState.collectAsState()
    val last by androidx.compose.runtime.produceState<Long?>(null, todayLogs.size) {
        value = uk.matty77o.leanline.data.LeanDb.get(ctx).dao().lastLog()?.let {
            java.time.LocalDate.ofEpochDay(it.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + it.minuteOfDay * 60_000L }
    }
    val s = uk.matty77o.leanline.engine.FastingTimer.state(now, last, start, hours, Dates.zone)
    fun hm(min: Long) = "${min / 60}h ${min % 60}m"
    AppCard(onClick = { nav.push(Route.Health) }, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val progress = if (s.eatingNow) 1f - s.nextChangeMin / (hours * 60f) else ((s.fastedMin ?: 0L) / s.targetFastMin.toFloat()).coerceIn(0f, 1f)
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(58.dp), strokeWidth = 6.dp,
                    color = if (s.eatingNow) OneUi.Green else OneUi.Purple, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Text(if (s.eatingNow) "🍽️" else "⏱️", fontSize = 20.sp)
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(if (s.eatingNow) "Eating window open" else s.fastedMin?.let { "Fasting ${hm(it)}" } ?: "Fasting", style = MaterialTheme.typography.titleMedium)
                Text(if (s.eatingNow) "Closes in ${hm(s.nextChangeMin)} (${Dates.time(s.windowEnd)}). Aim for balanced meals with protein."
                    else "Window opens in ${hm(s.nextChangeMin)} (${Dates.time(s.windowStart)}). Water, black tea and coffee are fine.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                Text("$label · never fast to make up for eating more", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
        // Optional: the fast as a live chip in the status bar (Android 16), so you don't need to open Lemy to check it.
        var chip by remember { mutableStateOf(uk.matty77o.leanline.motivate.LiveChips.fastOn(ctx)) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Show my fast in the status bar", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(chip, { chip = it; uk.matty77o.leanline.motivate.LiveChips.setFastOn(ctx, it) })
        }
    }
}

/** Notices, kept to one slim line: tap to see them all. */
@Composable
private fun Banners(m: DashboardModel) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(50)).background(OneUi.Orange.copy(alpha = 0.13f))
        .clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Info, null, tint = OneUi.Orange, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text(if (m.alerts.size == 1) m.alerts.first() else "${m.alerts.size} things to keep an eye on", style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(if (open) "Hide" else "See", style = MaterialTheme.typography.labelMedium, color = OneUi.Orange)
    }
    androidx.compose.animation.AnimatedVisibility(open) {
        AppCard(padding = 16.dp) {
            m.alerts.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
private fun heroData(m: DashboardModel, vm: AppViewModel): HeroData {
    val water by vm.water.collectAsState()
    val layout by uk.matty77o.leanline.ui.RingPrefs.load(androidx.compose.ui.platform.LocalContext.current).collectAsState()
    return HeroData(m.eaten.kcal, m.targets.kcal, m.activeKcal, m.activityBonusKcal, m.eaten.carbs, m.targets.carbs, m.eaten.fat, m.targets.fat,
        m.eaten.protein, m.targets.protein, m.day?.totalWaterMl ?: 0, water.targetMl, m.day?.steps, 10_000,
        m.eaten.sugars, m.targets.sugars, m.eaten.satFat, m.targets.satFat, m.eaten.fibre, m.targets.fibre, m.eaten.salt, m.targets.salt, layout)
}

@Composable
private fun Hero(m: DashboardModel) {
    val left = m.targets.kcal - m.eaten.kcal
    val white = Color.White
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(36.dp)).background(heroBrush())) {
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
    if (logWeight) LogWeightDialog(vm, Dates.today(), onDismiss = { logWeight = false }) { kg, bf, min, c ->
        vm.addWeight(kg, bf, Dates.today(), min, c); logWeight = false }
    TileRow {
        Tile(Icons.Rounded.MonitorWeight, OneUi.Blue, "Weight", "${f1(m.nowKg)} kg",
            "${signedKg(-m.actualLostKg)} since start · tap to log", Modifier.weight(1f)) { logWeight = true }
        Tile(Icons.Rounded.Bedtime, OneUi.Purple, "Sleep", m.day?.sleepHours?.let { uk.matty77o.leanline.engine.Hm.of(it) } ?: "-",
            m.day?.sleepSource?.let { "from $it" } ?: "tap to enter", Modifier.weight(1f)) { editDay = true }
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
                    val fx = uk.matty77o.leanline.ui.focusNutrient()
                    val fTotal = fx?.let { m -> items.sumOf { uk.matty77o.leanline.engine.TodayRings.foodValue(m, it.carbs, it.sugars, it.fat, it.satFat, it.salt, it.protein, it.fibre) ?: 0.0 } }
                    Text(if (b.eaten.kcal > 0) (if (fx != null && fTotal != null) uk.matty77o.leanline.engine.TodayRings.foodText(fx, fTotal).replaceFirstChar { it.uppercase() } + " · " else "") + "${f0(b.eaten.kcal)} / ${f0(b.adjusted.kcal)} kcal"
                        else "Suggested " + (fx?.let { uk.matty77o.leanline.engine.TodayRings.mealShare(it, m.targets, b.adjusted.kcal) }?.let { "$it · " } ?: "") + "${f0(b.adjusted.kcal)} kcal", style = MaterialTheme.typography.bodyMedium, color = Muted,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable {
                    nav.push(Route.AddFood(b.meal, Dates.today()))
                }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add to ${b.meal.label}", tint = MaterialTheme.colorScheme.onPrimary) }
            }
            androidx.compose.animation.AnimatedVisibility(isOpen) {
                Column(Modifier.padding(start = 72.dp, end = 18.dp, bottom = 10.dp)) {
                    if (items.isEmpty()) Text("Nothing logged yet. Tap + to add.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    items.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("${f0(l.grams)} ${unitOf(l.isLiquid)} · ${Dates.time(l.minuteOfDay)}", style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            val fx = uk.matty77o.leanline.ui.focusNutrient()
                            val fv = fx?.let { uk.matty77o.leanline.engine.TodayRings.foodValue(it, l.carbs, l.sugars, l.fat, l.satFat, l.salt, l.protein, l.fibre) }
                            Text(if (fx != null && fv != null) uk.matty77o.leanline.engine.TodayRings.foodText(fx, fv) else "${f0(l.kcal)} kcal", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
            if (i < m.meals.size - 1) HorizontalDivider(Modifier.padding(start = 72.dp, end = 14.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun GlucoseCard(m: DashboardModel, vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val g = m.glucose
    var hours by remember { mutableIntStateOf(6) }
    var points by remember { mutableStateOf<List<GPoint>>(emptyList()) }
    var meals by remember { mutableStateOf<List<GMeal>>(emptyList()) }
    var moves by remember { mutableStateOf<List<GMove>>(emptyList()) }
    var advice by remember { mutableStateOf<uk.matty77o.leanline.engine.GlucoseCoach.Advice?>(null) }
    val latestMs = g?.latest?.epochMs
    val now = remember(latestMs, m.eaten.kcal) { System.currentTimeMillis() }
    LaunchedEffect(latestMs, m.eaten.kcal) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val dao = uk.matty77o.leanline.data.LeanDb.get(ctx).dao()
            points = dao.glucoseSince(now - 24 * 3_600_000L).map { GPoint(it.epochMs, it.mmol) }
            val today = Dates.today()
            meals = dao.logsRange(today - 1, today).groupBy { it.epochDay to it.meal }.map { (k, l) ->
                GMeal(java.time.LocalDate.ofEpochDay(k.first).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + l.minOf { it.minuteOfDay } * 60_000L, l.sumOf { it.carbs }) }
            moves = dao.exercisesRange(today - 1, today).map { e ->
                val start = java.time.LocalDate.ofEpochDay(e.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + e.minuteOfDay * 60_000L
                GMove(start, start + (e.minutes * 60_000).toLong()) }
        }
        advice = runCatching { uk.matty77o.leanline.glucose.GlucoseLemy.advice(ctx) }.getOrNull()
    }
    AppCard {
        val src = if (AppSetup.source(ctx) == AppSetup.GlucoseSource.CAMAPS) "CamAPS FX" else "Nightscout"
        CardTitle("Glucose", g?.let { "$src · ${it.minutesAgo} min ago" } ?: src, Icons.Rounded.Bloodtype, OneUi.Red)
        GlucoseSourceBanner(latestMs) { vm.syncAll(true) }
        if (g == null) { Text("No readings yet.", color = Muted); return@AppCard }
        fun g1(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)
        val win = remember(points) { GlucoseWindowStats.of(points.filter { it.ms >= now - 3_600_000L }) }
        val c = glucoseColour(g.latest.mmol)
        // Big reading on the left; the arrow and status pill sit together on one line beside it, units underneath,
        // so the pill never gets squeezed onto two lines (e.g. "Very high" with large text).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(g1(g.latest.mmol), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(GlucoseWindowStats.arrow(win?.ratePer15).ifEmpty { Glucose.arrow(g.latest.direction) }, style = MaterialTheme.typography.headlineMedium, color = c)
                    Spacer(Modifier.width(8.dp))
                    val status = when { g.latest.mmol < 3.9 -> "Low"; g.latest.mmol > 13.9 -> "Very high"; g.latest.mmol > 10.0 -> "High"; else -> "In range" }
                    Text(status, style = MaterialTheme.typography.labelLarge, color = c, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(c.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 5.dp))
                }
                Text("mmol/L" + (win?.ratePer15?.let { " · ${if (it >= 0) "+" else "−"}${g1(kotlin.math.abs(it))}/15m" } ?: ""), style = MaterialTheme.typography.labelMedium, color = Muted,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        // Lemy only speaks up when there's something to say.
        advice?.takeIf { it.kind != uk.matty77o.leanline.engine.GlucoseCoach.Kind.STEADY }?.let { LemyGlucoseLine(it.text) }
        // High, with type 1 or type 2 diabetes: gentle exercise watched live, stopping at 7.5.
        if (inRangeOffered(m.profile.healthProfile().diabetes, g.latest.mmol, g.latest.epochMs) && !uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) {
            val nav = uk.matty77o.leanline.ui.LocalNav.current
            uk.matty77o.leanline.ui.TonalPillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.InRange) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🚶 Exercise till I'm in range") }
        }
        Spacer(Modifier.height(10.dp))
        ChartRangePills(hours) { hours = it }
        Spacer(Modifier.height(4.dp))
        GlucoseChart3(points, meals, moves, hours, now)
        Text("Yellow dots are meals (carbs), green bars are exercise. Press and drag the chart to read any time.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Journey(m: DashboardModel) = AppCard {
    val total = (m.profile.startWeightKg - m.profile.targetWeightKg).coerceAtLeast(0.01)
    val pctDone = (m.actualLostKg / total).coerceIn(0.0, 1.0)
    CardTitle("Journey to ${f0(m.profile.targetWeightKg)} kg", "${f0(pctDone * 100)}%")
    Row(verticalAlignment = Alignment.Bottom) {
        Text(f2(kotlin.math.abs(m.actualLostKg)), style = MaterialTheme.typography.displaySmall, color = uk.matty77o.leanline.ui.lostColor(m.actualLostKg))
        Text(" kg ${uk.matty77o.leanline.ui.lostWord(m.actualLostKg)}", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
    }
    TrendLine(m)
    Spacer(Modifier.height(14.dp))
    uk.matty77o.leanline.ui.Bar(pctDone, OneUi.Green, height = 12.dp)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        uk.matty77o.leanline.ui.FitLine("${f1(m.profile.startWeightKg)} kg", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Muted)
        uk.matty77o.leanline.ui.FitLine("${f1((total - m.actualLostKg).coerceAtLeast(0.0))} kg to go", Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        uk.matty77o.leanline.ui.FitLine("${f1(m.profile.targetWeightKg)} kg", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    Spacer(Modifier.height(10.dp))
    Expandable("What your weight is made of") {
        KeyValue("Scale reading", "${f1(m.latestKg)} kg", "Measured")
        KeyValue("Smoothed average", "${f1(m.trendKg)} kg", "Only used behind the scenes for goal-date predictions")
        m.meaning?.let { w ->
            KeyValue("Fat ${uk.matty77o.leanline.ui.lostWord(w.estFatLostKg)} (estimate)", "${f1(kotlin.math.abs(w.estFatLostKg))} kg", "Body-composition model, not a measurement", uk.matty77o.leanline.ui.lostColor(w.estFatLostKg))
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
        Note("Bracketed figures are shown but not added, so nothing is counted twice. These estimates are typically within ±10-15%.")
    }
    Expandable("How today's budget is set") {
        KeyValue("Maintenance (estimated)", "${f0(t.maintenanceKcal)} kcal")
        m.realBurn?.let { b ->
            KeyValue("Your real burn (learned)", "${f0(b.kcal)} ± ${f0(b.sd)} kcal",
                "Learned on your phone from ${b.days} fully logged days and your weight trend. The formula says ${f0(m.formulaMaintenance)} kcal.")
        }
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
    m.goalRange?.takeIf { it.likelyDays != null }?.let { g ->
        KeyValue("Likely window (learned)", "${g.earlyDays?.let { Dates.uk(Dates.today() + it) } ?: "-"} to ${g.lateDays?.let { Dates.uk(Dates.today() + it) } ?: "later"}",
            "8 in 10 chance, from your real weekly losses over ${g.weeks} weeks. Most likely ${Dates.uk(Dates.today() + g.likelyDays!!)}.")
    }
    KeyValue("Conservative", p.conservative.daysToTarget?.let { Dates.uk(Dates.today() + it) } ?: "-")
    KeyValue("Best case", p.best.daysToTarget?.let { Dates.uk(Dates.today() + it) } ?: "-")
    Expandable("Why this date") {
        Note("Based on ${p.basis}.")
        p.explanation.forEach { Note("• $it") }
    }
}

/** The smoothed trend as a small side note under the real number. */
@Composable
internal fun TrendLine(m: DashboardModel) {
    Text("From ${f1(m.profile.startWeightKg)} kg at the start to ${f1(m.nowKg)} kg now, on your scales.",
        style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
}


/** The 48-hour pause after a seizure, kept calm and short: when it ends, three plain lines, the details folded away. */
@Composable
private fun SeizurePauseCard(vm: AppViewModel, endMs: Long, last: uk.matty77o.leanline.engine.SeizureEvent?, onLog: () -> Unit) {
    val end = java.time.Instant.ofEpochMilli(endMs).atZone(Dates.zone)
    val left = ((endMs - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(0)
    AppCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(OneUi.Red.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Text("🛡️", fontSize = 22.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Resting after a seizure", style = MaterialTheme.typography.titleLarge)
                Text("Exercise paused until " + end.format(java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm", java.util.Locale.UK)),
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text("${left}h", style = MaterialTheme.typography.labelLarge, color = OneUi.Red,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(OneUi.Red.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        Spacer(Modifier.height(14.dp))
        listOf("🚫" to "No workouts, challenges or exercise reminders", "🍽️" to "Eat and drink normally. Logging is optional, no deficit", "📵" to "Workout apps you chose are blocked").forEach { (e, t) ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e, fontSize = 16.sp); Spacer(Modifier.width(10.dp)); Text(t, style = MaterialTheme.typography.bodyMedium)
            }
        }
        last?.let { Spacer(Modifier.height(6.dp)); SeizureRow(vm, it) }
        uk.matty77o.leanline.ui.Expandable("Safety and medical advice") {
            Text("This pause is an automatic precaution, not medical clearance. Get medical advice before exercising again, especially after a first, unusual or changed seizure.",
                style = MaterialTheme.typography.bodyMedium, color = Muted)
            Text("Call 999 for a first seizure, one lasting 5 minutes or more, seizures that repeat without recovery, a serious injury or trouble breathing.",
                style = MaterialTheme.typography.bodyMedium, color = OneUi.Red, modifier = Modifier.padding(top = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { vm.extendSeizureRestriction() }, modifier = Modifier.weight(1f)) { Text("Extend 48 h") }
            uk.matty77o.leanline.ui.TonalPillButton(onClick = onLog, modifier = Modifier.weight(1f)) { Text("Log another") }
        }
    }
}
