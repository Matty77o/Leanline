package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.SeizureGlucose
import uk.matty77o.leanline.report.DoctorReport
import uk.matty77o.leanline.report.ReportData
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.LocalReducedMotion
import uk.matty77o.leanline.ui.OneUi
import java.util.Locale

/**
 * "Show my GP": the doctor's report made for holding up on a phone. A short opening (the Lemy logo, then Lemy
 * says hello), then clean swipeable pages of the numbers that matter. Screen stays on while it's open.
 */
@Composable
fun GpViewScreen(vm: AppViewModel, days: Long) {
    val nav = LocalNav.current
    val reduced = LocalReducedMotion.current
    var data by remember { mutableStateOf<ReportData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val to = remember { Dates.today() }
    LaunchedEffect(days) { runCatching { vm.reportData(to - days + 1, to) }.onSuccess { data = it }.onFailure { error = it.message } }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    var introDone by remember { mutableStateOf(reduced) }
    val name = remember { vm.getApplication<android.app.Application>().getSharedPreferences("me", android.content.Context.MODE_PRIVATE).getString("name", "")?.trim().orEmpty() }

    Box(Modifier.fillMaxSize().background(GpColors.bg)) {
        when {
            !introDone -> GpIntro(name, days) { introDone = true }
            data != null -> GpPages(data!!, name, onClose = { nav.pop() })
            else -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (error != null) Text("Couldn't put it together: $error", color = Color.White) else CircularProgressIndicator(color = Color.White)
            }
        }
    }
}

object GpColors {
    val bg = Color(0xFF0B1F3A)
    val card = Color(0xFFFFFFFF)
    val ink = Color(0xFF1C2026)
    val muted = Color(0xFF6B7280)
    val tile = Color(0xFFF2F5F9)
    val navy = Color(0xFF0B1F3A)
    val blue = Color(0xFF1E66E0)
    val red = Color(0xFFD64545)
    val amber = Color(0xFFF0A92E)
    val green = Color(0xFF2E9E5B)
    val grey = Color(0xFF8A94A3)
}

/** Logo, then Lemy pops up with a hello, then the pages. Tap to skip. */
@Composable
private fun GpIntro(name: String, days: Long, onDone: () -> Unit) {
    val logo = remember { Animatable(0f) }
    var lemy by remember { mutableStateOf(false) }
    var words by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        logo.animateTo(1f, tween(700))
        delay(500); lemy = true
        delay(900); words = true
        delay(2200); onDone()
    }
    Column(Modifier.fillMaxSize().clickable { scope.launch { onDone() } }.systemBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(96.dp).scale(0.6f + 0.4f * logo.value)) {
            drawIntoCanvas { DoctorReport.drawLogo(it.nativeCanvas, 0f, 0f, size.width) }
        }
        Spacer(Modifier.height(14.dp))
        Text("LEMY", color = Color.White.copy(alpha = logo.value), fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
        Text("Health summary", color = Color(0xFF9DB4D6).copy(alpha = logo.value), fontSize = 15.sp)
        Spacer(Modifier.height(30.dp))
        AnimatedVisibility(lemy, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { c -> uk.matty77o.leanline.lemy.LemyView(c).apply { cave = true; mood = uk.matty77o.leanline.lemy.Mood.HAPPY; emerge() } },
                modifier = Modifier.size(150.dp))
        }
        AnimatedVisibility(words, enter = fadeIn(tween(400))) {
            Text("Hi, I'm ${uk.matty77o.leanline.lemy.LemyName.value}. Here's ${if (name.isNotBlank()) "$name's" else "a"} summary of the last ${periodWords(days)}, from what's been recorded in Lemy.",
                color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.10f)).padding(16.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Tap to skip", color = Color(0xFF9DB4D6), fontSize = 12.sp)
    }
}

private fun periodWords(days: Long) = when (days) { 14L -> "2 weeks"; 28L -> "4 weeks"; 91L -> "3 months"; else -> "$days days" }

private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
private fun date(day: Long) = java.time.LocalDate.ofEpochDay(day).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK))
private fun hm(min: Int) = String.format(Locale.UK, "%02d:%02d", (min / 60) % 24, min % 60)

private data class GpPageSpec(val title: String, val content: @Composable () -> Unit)

/** The professional part: one topic per page, swipe across. */
@Composable
fun GpPages(d0: ReportData, name: String, onClose: () -> Unit, startPage: Int = 0) {
    val d = DoctorReport.personalise(d0)
    val pages = gpPages(d, name)
    val pager = rememberPagerState(initialPage = startPage.coerceIn(0, pages.size - 1)) { pages.size }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(30.dp)) { drawIntoCanvas { DoctorReport.drawLogo(it.nativeCanvas, 0f, 0f, size.width) } }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(listOfNotNull(name.ifBlank { null }, d.ageYears?.let { "$it y" }, d.sex?.lowercase()?.replaceFirstChar { it.uppercase() }).joinToString(" · ").ifBlank { "Lemy summary" },
                    color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("${date(d.fromDay)} – ${date(d.toDay)}", color = Color(0xFF9DB4D6), fontSize = 12.sp)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp), pageSpacing = 10.dp) { i ->
            Column(Modifier.fillMaxSize().padding(vertical = 10.dp).clip(RoundedCornerShape(28.dp)).background(GpColors.card)
                .verticalScroll(rememberScrollState()).padding(22.dp)) {
                Text(pages[i].title.uppercase(Locale.UK), color = GpColors.blue, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                pages[i].content()
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(Modifier.padding(4.dp).size(if (i == pager.currentPage) 10.dp else 7.dp).clip(CircleShape)
                    .background(if (i == pager.currentPage) Color.White else Color.White.copy(alpha = 0.35f)))
            }
        }
        Text("Recorded by the patient in Lemy, not a clinical record. No diagnosis, treatment or insulin advice.",
            color = Color(0xFF9DB4D6), fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
    }
}

/** Big number tiles in two columns. Colour marks a value outside its usual target (red) or within it (green). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(vararg items: Triple<String, String, Color?>) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
        items.forEach { (value, label, flag) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(GpColors.tile).padding(14.dp)) {
                Text(value, color = flag ?: GpColors.navy, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.fillMaxWidth())
                Text(label, color = GpColors.muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable private fun Heading(t: String) = Text(t, color = GpColors.navy, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
@Composable private fun Bullet(t: String, color: Color = GpColors.ink) = Row(Modifier.padding(vertical = 3.dp)) {
    Text("•  ", color = GpColors.blue, fontSize = 15.sp); Text(t, color = color, fontSize = 15.sp)
}
@Composable private fun Small(t: String) = Text(t, color = GpColors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))

private fun ok(good: Boolean) = if (good) GpColors.green else GpColors.red

private fun gpPages(d: ReportData, name: String): List<GpPageSpec> = buildList {
    val s = DoctorReport.lemySummary(d)
    val obs = DoctorReport.observations(d)
    add(GpPageSpec("At a glance") {
        Text(s.headline, color = GpColors.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Tiles(*s.keyNumbers.map { (l, v) -> Triple(v, l, null as Color?) }.toTypedArray())
        d.health?.let { h ->
            val bits = listOfNotNull(h.diabetes.label.takeIf { h.diabetes.name !in setOf("NOT_SET", "NONE") }, h.conditions.ifBlank { null })
            if (bits.isNotEmpty()) { Heading("Health background"); bits.forEach { Bullet(it) } }
            if (h.medications.isNotBlank()) { Heading("Medicines (as entered)"); Bullet(h.medications) }
        }
        if (obs.isNotEmpty()) { Heading("For discussion"); obs.forEach { Bullet(it) } }
    })
    if (d.trend.size >= 2) add(GpPageSpec("Weight") {
        val first = d.trend.first(); val last = d.trend.last()
        val change = last.second - first.second
        val weeks = ((last.first - first.first).coerceAtLeast(1)) / 7.0
        Tiles(Triple((if (change <= 0) "−" else "+") + f1(kotlin.math.abs(change)) + " kg", "Trend change", null),
            Triple(f1(last.second) + " kg", "Trend now", null),
            Triple(f1(kotlin.math.abs(change) / weeks) + " kg", if (change <= 0) "Lost per week" else "Gained per week", null),
            Triple(d.heightCm?.let { f1(last.second / ((it / 100) * (it / 100))) } ?: "–", d.heightCm?.let { h -> "BMI (" + DoctorReport.bmiCategory(last.second / ((h / 100) * (h / 100))) + ")" } ?: "BMI",
                null))
        d.waistCm?.let { Small("Waist ${f1(it)} cm" + (d.waistDay?.let { day -> " on ${date(day)}" } ?: "")) }
        Heading("Trend (line) and weigh-ins (dots)")
        WeightChart(d)
        d.goalKg?.let { Small("Goal ${f1(it)} kg · ${d.weights.size} weigh-ins in this period") }
    })
    val g = d.glucose
    if (g != null && DoctorReport.showsGlucose(d)) add(GpPageSpec("Glucose") {
        TirBar(g)
        Spacer(Modifier.height(14.dp))
        Tiles(Triple(f1(g.inRangePct) + "%", "Time in range 3.9–10 (aim >70%)", ok(g.inRangePct > 70)),
            Triple(uk.matty77o.leanline.ui.d1(g.avg), "Mean mmol/L", null),
            Triple(f1(g.belowPct) + "%", "Below 3.9 (aim <4%)", ok(g.belowPct < 4)),
            Triple(f1(g.abovePct) + "%", "Above 10.0 (aim <25%)", ok(g.abovePct < 25)),
            Triple(uk.matty77o.leanline.ui.d1(g.gmiPct) + "%", "GMI (${f0(g.gmiMmolMol)} mmol/mol)", null),
            Triple(f1(g.cv) + "%", "Variability CV (aim ≤36%)", ok(g.cv <= 36)))
        Heading("Episodes (15 minutes or more)")
        Tiles(Triple("${g.lowEpisodes}", "Lows under 3.9", if (g.lowEpisodes > 0) GpColors.red else null),
            Triple("${g.veryLowEpisodes}", "Very lows under 3.0", if (g.veryLowEpisodes > 0) GpColors.red else null),
            Triple("${g.highEpisodes}", "Highs over 10.0", if (g.highEpisodes > 0) GpColors.amber else null),
            Triple("${g.veryHighEpisodes}", "Very highs over 13.9", if (g.veryHighEpisodes > 0) GpColors.red else null))
        Small("${f0(g.readings.toDouble())} readings" + (g.activePct?.let { " · CGM active ${f0(it)}%" } ?: "") + ". Targets: international consensus (Battelino 2019), for reference.")
    })
    val hy = d.hypos
    if (hy != null && hy.count > 0) add(GpPageSpec("Hypo treatments") {
        Tiles(Triple("${hy.count}", "Treated lows", null), Triple("${hy.daysWithTreatment}", "Days with one", null),
            Triple("${hy.maxPerDay}", "Most in a day", null), Triple(f1(hy.perDay), "Per day on average", null),
            Triple("${hy.repeated}", "Repeat lows within 2 h", if (hy.repeated > 0) GpColors.red else null),
            Triple("${hy.rebounds}", "Above 10 within 3 h after", if (hy.rebounds > 0) GpColors.red else null))
        Heading("Most recent")
        hy.treatments.sortedByDescending { it.epochMs }.take(8).forEach { t ->
            val z = java.time.Instant.ofEpochMilli(t.epochMs).atZone(Dates.zone)
            Bullet("${z.format(java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.UK))} · low ${f1(t.lowMmol)} · ${f0(t.sugarG)} g sugar" +
                (t.peakAfter?.let { " · peak after ${f1(it)}" } ?: ""))
        }
    })
    val history = d.seizureHistory.ifEmpty { d.seizureEvents }
    if (history.isNotEmpty()) add(GpPageSpec("Seizures (reported)") {
        val inPeriod = d.seizureEvents
        val diabetic = history.count { d.seizureFinding[it.recordedAtMs] == SeizureGlucose.Finding.LOW_AT_START }
        val epilepsy = history.count { d.seizureFinding[it.recordedAtMs] == SeizureGlucose.Finding.NOT_LOW_AT_START }
        Tiles(Triple("${inPeriod.size}", "In this period", if (inPeriod.isNotEmpty()) GpColors.red else null),
            Triple("${history.size}", "Recorded in total", null),
            *(if (d.seizureFinding.isNotEmpty()) arrayOf(Triple("$diabetic", SeizureGlucose.Finding.LOW_AT_START.label, GpColors.red),
                Triple("$epilepsy", SeizureGlucose.Finding.NOT_LOW_AT_START.label, GpColors.navy)) else emptyArray()))
        Heading("Per month")
        SeizureMonths(d, history)
        if (inPeriod.isNotEmpty()) {
            Heading("This period")
            inPeriod.sortedByDescending { it.recordedAtMs }.forEach { e ->
                val z = java.time.Instant.ofEpochMilli(e.recordedAtMs).atZone(Dates.zone)
                Bullet(z.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.UK)) + " · " +
                    uk.matty77o.leanline.engine.SeizureEnergy.duration(e.durationSec) + when (e.convulsive) { true -> " · shaking"; false -> " · no shaking"; null -> "" })
                d.seizureFinding[e.recordedAtMs]?.let { Text("     " + it.label, color = if (it == SeizureGlucose.Finding.LOW_AT_START) GpColors.red else GpColors.navy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                d.seizureGlucose[e.recordedAtMs]?.let { Text("     $it", color = GpColors.muted, fontSize = 13.sp) }
            }
        }
        Small("Entered by the patient; categories come from glucose readings only, not a diagnosis.")
    })
    add(GpPageSpec("Food") {
        Tiles(Triple(d.avgKcal?.let { f0(it) } ?: "–", "kcal a day (plan ${f0(d.targetKcal)})", null),
            Triple(d.avgProtein?.let { f0(it) + " g" } ?: "–", "Protein a day" + (d.targetProtein?.let { " (aim ${f0(it)})" } ?: ""), null),
            Triple(d.avgCarbs?.let { f0(it) + " g" } ?: "–", "Carbs a day", null),
            Triple(d.avgSugars?.let { f0(it) + " g" } ?: "–", "Sugars a day", null),
            Triple(d.avgFibre?.let { f0(it) + " g" } ?: "–", "Fibre a day (aim 30)", d.avgFibre?.let { ok(it >= 30) }),
            Triple(d.avgSalt?.let { f1(it) + " g" } ?: "–", "Salt a day (aim under 6)", d.avgSalt?.let { ok(it < 6) }))
        Small("${d.loggedDays} days logged" + (if (d.firstMealMin != null && d.lastMealMin != null) " · usually eats ${hm(d.firstMealMin)}–${hm(d.lastMealMin)}" else ""))
    })
    add(GpPageSpec("Activity and sleep") {
        Tiles(Triple(d.avgSteps?.let { f0(it) } ?: "–", "Steps a day", null),
            Triple("${d.exerciseSessions}", "Exercise sessions (${f0(d.exerciseMinutes)} min)", null),
            Triple(d.avgSleep?.let { uk.matty77o.leanline.engine.Hm.of(it) } ?: "–", "Sleep a night (guide 7–9 h)", d.avgSleep?.let { ok(it >= 7) }),
            Triple(if (d.avgBedMin != null && d.avgWakeMin != null) "${hm(d.avgBedMin)}–${hm(d.avgWakeMin)}" else "–", "Usual bed and wake", null))
        if (d.exerciseTypes.isNotEmpty()) { Heading("Exercise"); d.exerciseTypes.take(5).forEach { (t, n, min) -> Bullet("$t: $n × · ${f0(min)} min") } }
        d.avgFluidMl?.let { Small("Drinks about ${f1(it / 1000)} L a day") }
    })
    if (s.questions.isNotEmpty() || s.workOn.isNotEmpty()) add(GpPageSpec("Questions for today") {
        s.questions.forEach { Bullet(it) }
        if (s.workOn.isNotEmpty()) { Heading("What the patient is working on"); s.workOn.forEach { Bullet(it) } }
    })
}

@Composable
private fun WeightChart(d: ReportData) {
    val pts = d.trend; val dots = d.weights
    if (pts.size < 2) return
    val all = pts.map { it.second } + dots.map { it.second }
    val lo = all.min() - 0.5; val hi = all.max() + 0.5
    val x0 = d.fromDay.toDouble(); val x1 = d.toDay.toDouble().coerceAtLeast(x0 + 1)
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        fun px(day: Long) = ((day - x0) / (x1 - x0) * size.width).toFloat()
        fun py(kg: Double) = (size.height - (kg - lo) / (hi - lo) * size.height).toFloat()
        for (i in 0..3) { val y = size.height * i / 3f; drawLine(Color(0xFFE5E9EF), Offset(0f, y), Offset(size.width, y), 1.5f) }
        dots.forEach { (day, kg) -> drawCircle(Color(0xFF9DB4D6), 4.dp.toPx(), Offset(px(day), py(kg))) }
        val path = Path().apply { pts.forEachIndexed { i, (day, kg) -> if (i == 0) moveTo(px(day), py(kg)) else lineTo(px(day), py(kg)) } }
        drawPath(path, GpColors.blue, style = Stroke(3.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth()) {
        Text("${f1(hi - 0.5)} kg top", color = GpColors.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("${f1(lo + 0.5)} kg bottom", color = GpColors.muted, fontSize = 11.sp)
    }
}

@Composable
private fun TirBar(g: uk.matty77o.leanline.report.GlucoseStats) {
    val parts = listOf(g.veryLowPct to Color(0xFF8E1B1B), (g.belowPct - g.veryLowPct) to GpColors.red, g.inRangePct to GpColors.green,
        (g.abovePct - g.veryHighPct) to GpColors.amber, g.veryHighPct to Color(0xFFE0702E))
    Canvas(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))) {
        var x = 0f
        parts.forEach { (pct, c) -> val w = (pct.coerceAtLeast(0.0) / 100.0 * size.width).toFloat(); drawRect(c, Offset(x, 0f), Size(w, size.height)); x += w }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Low", color = GpColors.red, fontSize = 11.sp); Text("In range", color = GpColors.green, fontSize = 11.sp); Text("High", color = GpColors.amber, fontSize = 11.sp)
    }
}

@Composable
private fun SeizureMonths(d: ReportData, history: List<uk.matty77o.leanline.engine.SeizureEvent>) {
    val months = uk.matty77o.leanline.engine.SeizureTrend.monthlyByFinding(history, { d.seizureFinding[it.recordedAtMs] }, d.toDay, Dates.zone)
    val max = months.maxOf { (_, m) -> m.values.sum() }.coerceAtLeast(1)
    val colour = { f: SeizureGlucose.Finding? -> when (f) {
        SeizureGlucose.Finding.LOW_AT_START -> GpColors.red; SeizureGlucose.Finding.NOT_LOW_AT_START -> GpColors.navy; else -> GpColors.grey } }
    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
        val slot = size.width / months.size; val bw = slot * 0.6f
        months.forEachIndexed { i, (_, counts) ->
            var top = size.height
            listOf(SeizureGlucose.Finding.LOW_AT_START, SeizureGlucose.Finding.NOT_LOW_AT_START, SeizureGlucose.Finding.NO_READING, null).forEach { f ->
                val n = counts[f] ?: 0
                if (n > 0) {
                    val h = n.toFloat() / max * (size.height - 6f)
                    drawRect(colour(f), Offset(slot * i + (slot - bw) / 2, top - h), Size(bw, h)); top -= h
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        months.forEach { (m, counts) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${counts.values.sum()}", color = GpColors.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(m.format(java.time.format.DateTimeFormatter.ofPattern("MMM", Locale.UK)).replace("Sept", "Sep"), color = GpColors.muted, fontSize = 10.sp)
            }
        }
    }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(GpColors.red to "Possibly Diabetes Induced", GpColors.navy to "Possibly Epilepsy Induced", GpColors.grey to "Not checked").forEach { (c, t) ->
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(c)); Text(" $t   ", color = GpColors.muted, fontSize = 10.sp)
        }
    }
}
