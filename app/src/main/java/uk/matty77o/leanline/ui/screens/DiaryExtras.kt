package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ToiletEntity
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.IconBadge
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.TimeChip
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.toInput

private val URINE_COLOURS = listOf(0xFFFBF8DC, 0xFFF8F2B0, 0xFFF4EA82, 0xFFF0DE57, 0xFFE8CC37, 0xFFD9B323, 0xFFC4971A, 0xFF9E7414).map { Color(it) }
private val BRISTOL = listOf(
    "Separate hard lumps", "Lumpy, sausage-shaped", "Sausage with cracks", "Smooth, soft sausage",
    "Soft blobs, clear edges", "Mushy, ragged edges", "Watery, no solid pieces")

/** Rough mass of a bowel movement by size, used only to explain the scales. */
fun stoolGrams(size: String?) = when (size) { "SMALL" -> 100.0; "LARGE" -> 300.0; else -> 200.0 }

@Composable
fun ToiletCard(vm: AppViewModel, day: Long) {
    val nav = LocalNav.current
    val visits by vm.dayToilet.collectAsState()
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Wc, OneUi.Blue, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Toilet", style = MaterialTheme.typography.titleLarge)
                val urineMl = visits.mapNotNull { it.urineMl }.sum()
                val stool = visits.filter { it.bowel }.sumOf { stoolGrams(it.stoolSize) }
                Text(if (visits.isEmpty()) "Optional: helps explain scale changes"
                    else "${visits.count { it.urine }} wee · ${visits.count { it.bowel }} poo" + if (urineMl + stool > 0) " · ≈${f1((urineMl + stool) / 1000.0)} kg out" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("Wee", true, false), Triple("Poo", false, true), Triple("Both", true, true)).forEach { (l, u, b) ->
                Text(l, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable { nav.push(Route.ToiletEdit(day, null, u, b)) }.padding(vertical = 11.dp))
            }
        }
        visits.forEach { t ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.push(Route.ToiletEdit(day, t.id, t.urine, t.bowel)) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(Dates.time(t.minuteOfDay), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(54.dp))
                Text(listOfNotNull(if (t.urine) "Wee" + (t.urineMl?.let { " ${it} ml" } ?: "") else null,
                    if (t.bowel) "Poo" + (t.bristol?.let { " type $it" } ?: "") else null, if (t.other) "Other" else null,
                    if (t.overnight) "overnight" else null).joinToString(" · "), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (t.urineColour != null) Box(Modifier.size(16.dp).clip(CircleShape).background(URINE_COLOURS[(t.urineColour - 1).coerceIn(0, 7)]).border(1.dp, Muted, CircleShape))
            }
        }
        Note("Toilet visits change scale weight but burn no meaningful calories and aren't fat loss.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToiletEditScreen(vm: AppViewModel, r: Route.ToiletEdit) {
    val nav = LocalNav.current
    val visits by vm.dayToilet.collectAsState()
    val existing = r.id?.let { id -> visits.firstOrNull { it.id == id } }
    val now = Dates.nowMinute()
    var minute by remember(existing) { mutableStateOf(existing?.minuteOfDay ?: now) }
    var urine by remember(existing) { mutableStateOf(existing?.urine ?: r.urine) }
    var bowel by remember(existing) { mutableStateOf(existing?.bowel ?: r.bowel) }
    var other by remember(existing) { mutableStateOf(existing?.other ?: false) }
    var ml by remember(existing) { mutableStateOf(existing?.urineMl?.toString() ?: "") }
    var colour by remember(existing) { mutableStateOf(existing?.urineColour) }
    var urgency by remember(existing) { mutableStateOf(existing?.urgency) }
    var overnight by remember(existing) { mutableStateOf(existing?.overnight ?: (now >= 23 * 60 || now < 6 * 60)) }
    var bristol by remember(existing) { mutableStateOf(existing?.bristol) }
    var size by remember(existing) { mutableStateOf(existing?.stoolSize) }
    var straining by remember(existing) { mutableStateOf(existing?.straining) }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }

    SubPage(if (existing != null) "Edit visit" else "Toilet visit", { nav.pop() }, "Everything below is optional") {
        item {
            AppCard {
                TimeChip(minute, "Time") { minute = it }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Wee", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(urine, { urine = it }) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Poo", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(bowel, { bowel = it }) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Something else", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(other, { other = it }) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Overnight (woke up to go)", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(overnight, { overnight = it }) }
            }
        }
        if (urine) item {
            AppCard {
                CardTitle("Wee")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Small" to 150, "Medium" to 300, "Large" to 450).forEach { (l, v) ->
                        uk.matty77o.leanline.ui.Pill("$l ~$v", ml == v.toString(), Modifier.weight(1f)) { ml = v.toString() }
                    }
                }
                NumField("Volume, if measured", ml, { ml = it.filter(Char::isDigit) }, suffix = "ml", decimal = false)
                Spacer(Modifier.height(10.dp))
                Text("Colour", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    URINE_COLOURS.forEachIndexed { i, c ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(c).border(if (colour == i + 1) 3.dp else 1.dp,
                            if (colour == i + 1) MaterialTheme.colorScheme.primary else Muted, CircleShape).clickable { colour = if (colour == i + 1) null else i + 1 })
                    }
                }
                Note("Pale straw (2-3) usually means well hydrated; darker often means drink more. This is general guidance, not a diagnosis.")
                Spacer(Modifier.height(10.dp))
                Text("Urgency", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp))
                PillRow(listOf("None", "Some", "Urgent"), urgency ?: -1) { urgency = if (urgency == it) null else it }
            }
        }
        if (bowel) item {
            AppCard {
                CardTitle("Poo")
                Text("Bristol Stool Chart", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                BRISTOL.forEachIndexed { i, d ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (bristol == i + 1) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { bristol = if (bristol == i + 1) null else i + 1 }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp))
                        Text(d, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Amount", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp))
                PillRow(listOf("Small", "Medium", "Large"), listOf("SMALL", "MEDIUM", "LARGE").indexOf(size)) { size = listOf("SMALL", "MEDIUM", "LARGE")[it] }
                Spacer(Modifier.height(10.dp))
                Text("Straining", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp))
                PillRow(listOf("No", "Yes"), when (straining) { false -> 0; true -> 1; null -> -1 }) { straining = it == 1 }
            }
        }
        item { AppCard { TextFieldRow("Notes", notes, { notes = it }) } }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                vm.saveToilet(ToiletEntity(id = existing?.id ?: 0, epochDay = r.day, minuteOfDay = minute, urine = urine, bowel = bowel, other = other,
                    urineMl = if (urine) ml.toIntOrNull() else null, urineColour = if (urine) colour else null, urgency = if (urine) urgency else null, overnight = overnight,
                    bristol = if (bowel) bristol else null, stoolSize = if (bowel) size else null, straining = if (bowel) straining else null, notes = notes.trim()))
                nav.pop()
            }, enabled = urine || bowel || other, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text("Save", style = MaterialTheme.typography.titleMedium)
            }
            if (existing != null) uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.deleteToilet(existing); nav.pop() }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Delete visit", color = OneUi.Red) }
        }
    }
}

@Composable
fun DrinksCard(vm: AppViewModel, day: Long) {
    val haptic = LocalHapticFeedback.current
    val drinks by vm.dayWater.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val target = vm.water.collectAsState().value.targetMl
    val total = (de?.totalWaterMl ?: 0)
    val hc = de?.hcWaterMl ?: 0
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.WaterDrop, OneUi.Teal, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Water and drinks", style = MaterialTheme.typography.titleLarge)
                Text("${uk.matty77o.leanline.engine.Fluid.label(total)} of ${uk.matty77o.leanline.engine.Fluid.label(target)}" + if (hc > 0) " · ${f0(hc.toDouble())} ml from Health Connect" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        uk.matty77o.leanline.ui.Bar(total.toDouble() / target, OneUi.Teal, height = 10.dp)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(150 to "Cup", 250 to "Glass", 330 to "Can", 500 to "Bottle").forEach { (ml, l) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(OneUi.Teal.copy(alpha = 0.12f)).clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.addWater(ml, day, if (day == Dates.today()) Dates.nowMinute() else 12 * 60)
                }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("+$ml", style = MaterialTheme.typography.labelLarge, color = OneUi.Teal)
                    Text(l, style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
        drinks.forEach { w ->
            // Swipe left to remove (with Undo); TalkBack users get "Remove" in the row's actions.
            androidx.compose.runtime.key(w.id) {
                uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deleteDrinkWithUndo(w) }, removeLabel = "Remove ${w.ml} ml", modifier = Modifier.padding(top = 4.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Dates.time(w.minuteOfDay), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(54.dp))
                        Text("${w.ml} ml " + w.kind.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        if (drinks.isNotEmpty()) Note("Swipe a drink left to remove it.")
        Note("Drinks you log as food (tea, juice, beer) count towards energy. Here you log water so hydration can be compared with toilet visits and sleep.")
    }
}

private data class TimelineItem(val minute: Int, val icon: ImageVector, val tint: Color, val title: String, val detail: String, val onClick: (() -> Unit)? = null)

/** Everything on one day in time order. */
@Composable
fun TimelineView(vm: AppViewModel, m: DashboardModel, day: Long) {
    val nav = LocalNav.current
    val logs by vm.dayLogs.collectAsState()
    val ex by vm.dayExercises.collectAsState()
    val drinks by vm.dayWater.collectAsState()
    val toilet by vm.dayToilet.collectAsState()
    val weights by vm.weights.collectAsState()
    val glucose by vm.glucose.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val seizures by vm.seizureEvents.collectAsState()
    val seizureGlucose by androidx.compose.runtime.produceState(emptyMap<Long, uk.matty77o.leanline.engine.SeizureGlucose.Result>(), seizures, day) {
        value = seizures.mapNotNull { e -> vm.seizureGlucose(e, withInsulin = false)?.let { e.recordedAtMs to it } }.toMap()
    }
    val body = m.metabolic.body(m.trendKg)
    val startMs = java.time.LocalDate.ofEpochDay(day).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
    val items = buildList {
        de?.sleepHours?.let { add(TimelineItem(0, Icons.Rounded.Bedtime, OneUi.Purple, "Sleep ${uk.matty77o.leanline.engine.Hm.of(it)}", de?.sleepSource ?: "")) }
        logs.forEach { l -> add(TimelineItem(l.minuteOfDay, Icons.Rounded.Restaurant, OneUi.Amber, l.name, "${f0(l.grams)} ${unitOf(l.isLiquid)} · ${f0(l.kcal)} kcal · ${l.meal.lowercase()}")) }
        drinks.forEach { w -> add(TimelineItem(w.minuteOfDay, Icons.Rounded.WaterDrop, OneUi.Teal, "${w.ml} ml water", "")) }
        val hiddenWalks = uk.matty77o.leanline.engine.WalkGroups.hidden(walkGroups(ex))
        ex.filter { it.id !in hiddenWalks }.forEach { e ->
            val r = Exercise.evaluate(body, e.toInput())
            add(TimelineItem(e.minuteOfDay, Icons.Rounded.FitnessCenter, OneUi.Orange, (runCatching { ExerciseType.valueOf(e.type).label }.getOrDefault(e.type)) + " ${f0(e.minutes)} min",
                "${f0(r.netKcal)} kcal${if (!r.counted) " (in steps)" else ""} · ${e.source}") { nav.push(Route.ExerciseDetail(e.id)) })
        }
        toilet.forEach { t -> add(TimelineItem(t.minuteOfDay, Icons.Rounded.Wc, OneUi.Blue, listOfNotNull(if (t.urine) "Wee" else null, if (t.bowel) "Poo" else null, if (t.other) "Other" else null).joinToString(" + "),
            listOfNotNull(t.urineMl?.let { "$it ml" }, t.bristol?.let { "type $it" }).joinToString(" · ")) { nav.push(Route.ToiletEdit(day, t.id, t.urine, t.bowel)) }) }
        // Seizures you recorded: the time it started, how long it lasted (if known) and any notes.
        seizures.filter { it.recordedAtMs in startMs until startMs + 86_400_000L }.forEach { s ->
            val min = ((s.recordedAtMs - startMs) / 60_000L).toInt()
            add(TimelineItem(min, Icons.Rounded.Bolt, OneUi.Red, "Seizure",
                listOfNotNull(if (s.durationSec != null) "Lasted " + uk.matty77o.leanline.engine.SeizureEnergy.duration(s.durationSec) else "How long: not known",
                    when (s.convulsive) { true -> "shaking or jerking"; false -> "no shaking"; null -> null },
                    seizureGlucose[s.recordedAtMs]?.let { r -> r.finding.label + (r.atStart?.let { " (" + String.format(java.util.Locale.UK, "%.1f", it) + " mmol/L)" } ?: "") },
                    s.notes.takeIf { it.isNotBlank() }).joinToString(" · ")))
        }
        weights.filter { it.epochDay == day }.forEach { w -> add(TimelineItem(w.minuteOfDay, Icons.Rounded.MonitorWeight, OneUi.Blue, "Weighed ${f1(w.kg)} kg", w.source)) }
        // Glucose: one point per hour to keep it readable
        glucose.filter { it.epochMs in startMs until startMs + 86_400_000L }.groupBy { ((it.epochMs - startMs) / 3_600_000L).toInt() }
            .forEach { (h, l) -> val g = l.first(); add(TimelineItem(h * 60 + ((g.epochMs - startMs) / 60000% 60).toInt(), Icons.Rounded.Bloodtype, OneUi.Red,
                "Glucose ${uk.matty77o.leanline.ui.d1(g.mmol)} mmol/L ${uk.matty77o.leanline.ui.Glucose.arrow(g.direction)}", "Nightscout")) }
        de?.steps?.let { add(TimelineItem(24 * 60 - 1, Icons.AutoMirrored.Rounded.DirectionsWalk, OneUi.Orange, "${f0(it.toDouble())} steps for the day", de?.stepsSource ?: "")) }
    }.sortedBy { it.minute }
    AppCard(padding = 14.dp) {
        if (items.isEmpty()) Note("Nothing recorded for this day yet.", Modifier.padding(10.dp))
        items.forEachIndexed { i, it ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (it.onClick != null) Modifier.clickable(onClick = it.onClick) else Modifier)
                .padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
                Text(if (it.minute == 0 && it.icon == Icons.Rounded.Bedtime) "night" else if (it.minute >= 24 * 60 - 1) "day" else Dates.time(it.minute),
                    style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.width(52.dp).padding(top = 8.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconBadge(it.icon, it.tint, 34.dp)
                    if (i < items.size - 1) Box(Modifier.width(2.dp).height(18.dp).background(MaterialTheme.colorScheme.outline))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Text(it.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (it.detail.isNotBlank()) Text(it.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
}
