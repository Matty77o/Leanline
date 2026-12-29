package uk.matty77o.leanline.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Fitbit
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.Rowing
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Sports
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Elevator
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.engine.ClaimVerdict
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Gait
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.ocr.WorkoutOcr
import uk.matty77o.leanline.ocr.WorkoutScan
import uk.matty77o.leanline.track.Stride
import uk.matty77o.leanline.track.AutoWalkDetection
import uk.matty77o.leanline.track.WalkTrackerService
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.TimeChip
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.toDoubleUk
import uk.matty77o.leanline.ui.toInput

val ExerciseType.icon: ImageVector get() = when (this) {
    ExerciseType.WALKING -> Icons.AutoMirrored.Rounded.DirectionsWalk
    ExerciseType.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    ExerciseType.HIKING -> Icons.Rounded.Hiking
    ExerciseType.CYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike
    ExerciseType.SWIMMING -> Icons.Rounded.Pool
    ExerciseType.WEIGHTS -> Icons.Rounded.FitnessCenter
    ExerciseType.HOME_WORKOUT -> Icons.Rounded.SportsGymnastics
    ExerciseType.GYM_CIRCUIT -> Icons.Rounded.Fitbit
    ExerciseType.ROWING -> Icons.Rounded.Rowing
    ExerciseType.ELLIPTICAL -> Icons.Rounded.Elevator
    ExerciseType.FOOTBALL -> Icons.Rounded.SportsSoccer
    ExerciseType.DANCING -> Icons.Rounded.MusicNote
    ExerciseType.YOGA -> Icons.Rounded.SelfImprovement
    ExerciseType.OTHER -> Icons.Rounded.Sports
}

private val DISTANCE_TYPES = setOf(ExerciseType.WALKING, ExerciseType.RUNNING, ExerciseType.HIKING, ExerciseType.CYCLING, ExerciseType.SWIMMING, ExerciseType.ROWING)

@Composable
private fun TypeTile(t: ExerciseType, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(t.icon, null, tint = fg)
        Spacer(Modifier.height(6.dp))
        Text(t.label, style = MaterialTheme.typography.labelMedium, color = fg, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExerciseScreen(vm: AppViewModel, m: DashboardModel, r: Route.AddExercise) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(ExerciseType.HOME_WORKOUT) }
    var intensity by remember { mutableStateOf(Intensity.MODERATE) }
    var minute by remember { mutableStateOf((Dates.nowMinute() - 30).coerceAtLeast(0)) }
    var minutes by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var kcalTotal by remember { mutableStateOf(false) }
    var dist by remember { mutableStateOf("") }
    var hr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val mins = minutes.toDoubleUk()
    val entity = mins?.takeIf { it > 0 }?.let {
        ExerciseEntity(epochDay = r.day, minuteOfDay = minute, type = type.name, intensity = intensity.name, minutes = it,
            distanceKm = if (type in DISTANCE_TYPES) dist.toDoubleUk() else null, avgHr = hr.toDoubleUk(), claimedKcal = kcal.toDoubleUk(),
            useClaimed = false, countedInSteps = type.stepBased, notes = notes.trim(), source = "Manual",
            claimedType = if (kcal.isNotBlank()) (if (kcalTotal) "TOTAL" else "ACTIVE") else null)
    }
    val result = entity?.let { Exercise.evaluate(m.metabolic.body(m.trendKg), it.toInput()) }
    val seizureEvents by vm.seizureEvents.collectAsState()
    val restrictionEndSeizure by vm.seizureRestrictionEndMs.collectAsState()
    val restrictionEndBreak by vm.breakEndMs.collectAsState()
    val restrictionEnd = maxOf(restrictionEndSeizure, restrictionEndBreak)
    val onBreakNow = System.currentTimeMillis() < restrictionEndBreak && System.currentTimeMillis() >= restrictionEndSeizure
    val exercisePaused = System.currentTimeMillis() < restrictionEnd

    SubPage("Add exercise", { nav.pop() }, Dates.friendly(r.day)) {
        if (exercisePaused) item {
            AppCard(padding = 16.dp) {
                Text("Workout logging is paused", style = MaterialTheme.typography.titleMedium, color = OneUi.Red)
                Text(if (onBreakNow) "You're on a break until " + uk.matty77o.leanline.ui.screens.breakEndText(restrictionEnd) + ". Exercise is off until then, or end the break early from Today." else "Following your reported seizure, exercise is suspended until " + java.time.Instant.ofEpochMilli(restrictionEnd).atZone(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", java.util.Locale.UK)) + ".", style = MaterialTheme.typography.bodyMedium)
                Text("The 48-hour pause is a precaution, not medical clearance. Seek medical advice before returning to exercise.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        item {
            AppCard(padding = 16.dp) {
                Text("What did you do?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
                ExerciseType.entries.chunked(3).forEach { rowTypes ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTypes.forEach { t -> TypeTile(t, t == type, Modifier.weight(1f)) { type = t } }
                        repeat(3 - rowTypes.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Details")
                TimeChip(minute, "Started") { minute = it }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Duration", minutes, { minutes = it }, Modifier.weight(1f), suffix = "min")
                    NumField("Calories from app", kcal, { kcal = it }, Modifier.weight(1f), suffix = "kcal")
                }
                if (kcal.isNotBlank()) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (kcalTotal) "Total calories" else "Active calories", style = MaterialTheme.typography.bodyLarge)
                        Text("Most apps (Samsung Health, Google Fit) show active calories", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(kcalTotal, { kcalTotal = it })
                }
                if (type in DISTANCE_TYPES) NumField("Distance (optional)", dist, { dist = it }, suffix = "km")
                Spacer(Modifier.height(8.dp))
                Text("Effort", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                PillRow(Intensity.entries.map { it.label }, intensity.ordinal) { intensity = Intensity.entries[it] }
                NumField("Average heart rate (optional)", hr, { hr = it }, suffix = "bpm", decimal = false)
                TextFieldRow("Name or notes (optional)", notes, { notes = it })
                if (type.stepBased) Note("${type.label} is picked up by your step count, so it won't be added on top. It's shown for your records.")
            }
        }
        if (result != null) item {
            AppCard {
                CardTitle("Lemy's check")
                KeyValue("Above resting (added to your day)", if (result.counted) "${f0(result.netKcal)} kcal" else "in your steps", result.method)
                if (result.stepOverlapKcal >= 1) KeyValue("Already in your steps", "−${f0(result.stepOverlapKcal)} kcal",
                    "Your step counter picked up steps during this session, so their walking calories are counted there, not twice")
                result.check?.let { c ->
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tag(c.verdict.label, if (c.verdict == ClaimVerdict.PLAUSIBLE) OneUi.Green else OneUi.Orange)
                        Text("  expected ${f0(c.expectedLow)}-${f0(c.expectedHigh)} ${if (c.active) "active" else "total"} kcal", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (c.verdict != ClaimVerdict.PLAUSIBLE) Note("After saving, you can add a screenshot from your fitness app and Lemy will read it to check.")
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                val e = entity!!
                scope.launch {
                    val id = vm.addExerciseNow(e)
                    val ask = result?.check?.verdict?.let { it != ClaimVerdict.PLAUSIBLE } == true
                    nav.replace(Route.ExerciseDetail(id, askScreenshot = ask))
                }
            }, enabled = entity != null && !exercisePaused, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text("Save", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun ExerciseDetailScreen(vm: AppViewModel, m: DashboardModel, r: Route.ExerciseDetail) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val flow = remember(r.id) { vm.exercise(r.id) }
    val e by flow.collectAsState(initial = null)
    if (e == null) { SubPage("Workout", { nav.pop() }) { item { Note("Loading…", Modifier.padding(24.dp)) } }; return }
    val ex = e!!
    val type = runCatching { ExerciseType.valueOf(ex.type) }.getOrDefault(ExerciseType.OTHER)
    val body = m.metabolic.body(m.trendKg)
    val res = Exercise.evaluate(body, ex.toInput())
    var scan by remember { mutableStateOf<WorkoutScan?>(null) }
    var reading by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { reading = true; scanError = null
            scope.launch {
                try { scan = WorkoutOcr.read(ctx, uri).also { if (!it.anything) scanError = "Couldn't find workout numbers in that image. Try a clearer screenshot of the summary." } }
                catch (t: Throwable) { scanError = "Couldn't read the image: ${t.message}" }
                reading = false
            }
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val sameDay = (vm.recentExercises.collectAsState().value + vm.todayExercises.collectAsState().value).filter { it.epochDay == ex.epochDay }.distinctBy { it.id }
    val others = walkGroups(sameDay)[ex.id].orEmpty().mapNotNull { id -> sameDay.firstOrNull { it.id == id } }.sortedBy { it.minuteOfDay }
    val gpsInside = others.filter { it.source == "Lemy GPS" }
    val appPieces = others.filter { it.source != "Lemy GPS" }
    // Workouts Lemy counted with the camera during the exercise lock: Lemy's own figure, not another app's,
    // so there's nothing to double-check against a fitness app.
    val byCamera = ex.verifiedBy == "Reps counted by camera"

    SubPage("${type.label} · ${f0(ex.minutes)} min", { nav.pop() }, "${Dates.friendly(ex.epochDay)} at ${Dates.time(ex.minuteOfDay)} · ${ex.source}") {
        if (r.askScreenshot && ex.verifiedBy == null && !byCamera && scan == null) item {
            AppCard {
                Text("That figure looks ${if (res.check?.verdict == ClaimVerdict.HIGH) "higher" else "lower"} than expected", style = MaterialTheme.typography.titleMedium, color = OneUi.Orange)
                Note("Add a screenshot of the workout summary from Samsung Health or your fitness app. Lemy reads it on your phone and shows you what it found before changing anything.")
                uk.matty77o.leanline.ui.PillButton(onClick = { pick() }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)) {
                    Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text("Add screenshot")
                }
            }
        }
        item {
            AppCard {
                CardTitle("Energy", icon = type.icon, tint = OneUi.Orange)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(f0(res.netKcal), style = MaterialTheme.typography.displaySmall, color = if (res.counted) OneUi.Orange else Muted)
                    Text(" kcal above resting", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
                }
                Note(if (res.counted) "This is what's added to today's energy use." else "Not added: your step count already includes this ${type.label.lowercase()}, so adding it would count it twice.")
                Spacer(Modifier.height(8.dp))
                KeyValue("Total burned during the session", "${f0(res.grossKcal)} kcal", "Includes the ${f0(res.grossKcal - res.netKcal)} kcal you'd have burned resting anyway")
                val share = uk.matty77o.leanline.engine.FuelBurn.fatShare(runCatching { Intensity.valueOf(ex.intensity) }.getOrNull())
                KeyValue("Fuel used (estimate)", "≈${f1(uk.matty77o.leanline.engine.FuelBurn.fatG(res.netKcal, share))} g fat · ≈${f1(uk.matty77o.leanline.engine.FuelBurn.carbG(res.netKcal, share))} g sugar/carbs",
                    "${type.label} at ${(runCatching { Intensity.valueOf(ex.intensity) }.getOrNull() ?: Intensity.MODERATE).label.lowercase()} effort: about ${f0(share * 100)}% from fat. Easier effort uses more fat, harder uses more glucose and glycogen")
                Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                    Text("How it's estimated", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(if (byCamera) "${ex.source} counted your reps with the camera, and worked out the calories from them and your weight" else res.method,
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 3.dp))
                }
                if (!byCamera) ex.claimedKcal?.let { KeyValue("${ex.source} says", "${f0(it)} ${if (ex.claimedType == "TOTAL") "total" else "active"} kcal") }
                ex.verifiedBy?.let { Row(Modifier.padding(top = 6.dp)) { Tag("Verified: $it", OneUi.Green) } }
            }
        }
        res.check?.takeIf { !byCamera }?.let { c -> item {
            AppCard {
                CardTitle(if (c.verdict == ClaimVerdict.PLAUSIBLE) "Why this looks reasonable" else "Why this needs a second look")
                Bar3(c.claimed, c.expectedLow, c.expectedHigh)
                Text("For ${f0(ex.minutes)} min of ${type.label.lowercase()} at ${String.format(java.util.Locale.UK, "%.1f", m.trendKg)} kg, ${if (c.active) "active" else "total"} energy is normally ${f0(c.expectedLow)}-${f0(c.expectedHigh)} kcal" +
                    (ex.avgHr?.let { ", including what your average heart rate of ${f0(it)} bpm suggests" } ?: "") + ".",
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                c.reasons.forEach { Note("• $it") }
            }
        } }
        if (appPieces.isNotEmpty()) item {
            AppCard {
                CardTitle("Also recorded", icon = Icons.Rounded.MyLocation)
                Note("These are other apps' copies of the same walk. They're merged into this one, so nothing is counted twice.")
                appPieces.forEach { o ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { nav.push(Route.ExerciseDetail(o.id)) }.padding(vertical = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${Dates.time(o.minuteOfDay)} · ${f0(o.minutes)} min", style = MaterialTheme.typography.bodyLarge)
                            Text(o.source, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        o.sessionSteps?.let { Text("${f0(it.toDouble())} steps", style = MaterialTheme.typography.bodyMedium, color = Muted) }
                    }
                }
            }
        }
        if (gpsInside.isNotEmpty()) item {
            AppCard {
                CardTitle("GPS during this walk", icon = Icons.Rounded.MyLocation)
                val km = gpsInside.sumOf { it.distanceKm ?: 0.0 }
                val mins = gpsInside.sumOf { it.minutes }
                Note("Lemy tracked ${gpsInside.size} ${if (gpsInside.size == 1) "stretch" else "stretches"} of this walk with GPS. They're shown here instead of as separate walks, so nothing is counted twice.")
                KeyValue("GPS distance", "${f2(km)} km", "Over ${f0(mins)} of the ${f0(ex.minutes)} min")
                if (mins > 0 && km > 0) KeyValue("Average pace while tracked", "${f1(km / (mins / 60.0))} km/h",
                    "≈ ${f1(Gait.met(km / (mins / 60.0)))} MET: ${Gait.intensity(km / (mins / 60.0)).label.lowercase()} effort")
                gpsInside.sumOf { it.sessionSteps ?: 0 }.takeIf { it > 0 }?.let { st -> KeyValue("Steps while tracked", f0(st.toDouble()), "Cadence ${f0(st / mins)} steps/min") }
                gpsInside.forEach { g ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { nav.push(Route.ExerciseDetail(g.id)) }.padding(vertical = 8.dp)) {
                        Text("${Dates.time(g.minuteOfDay)} · ${f0(g.minutes)} min" + (g.distanceKm?.let { " · ${f2(it)} km" } ?: "") +
                            (g.avgSpeedKmh?.let { " · ${f1(it)} km/h" } ?: ""), style = MaterialTheme.typography.bodyLarge)
                        g.route?.let { RouteMap(it) }
                    }
                }
            }
        }
        if (ex.avgSpeedKmh != null) item {
            AppCard {
                CardTitle("GPS analysis", icon = Icons.Rounded.MyLocation)
                KeyValue("Average pace", "${f1(ex.avgSpeedKmh)} km/h", "≈ ${f1(Gait.met(ex.avgSpeedKmh))} MET by the ACSM equation: ${Gait.intensity(ex.avgSpeedKmh).label.lowercase()} effort")
                ex.distanceKm?.let { KeyValue("Distance", "${f2(it)} km") }
                ex.ascentM?.let { KeyValue("Climbed", "${f0(it)} m", "From GPS heights. Your steps assume flat ground, so the climb is added on top (going down isn't counted)") }
                ex.sessionSteps?.let { st ->
                    KeyValue("Steps in Health Connect", f0(st.toDouble()), "Cadence ${f0(st / ex.minutes)} steps/min")
                    ex.distanceKm?.let { d -> KeyValue("Your measured stride", "${f2(d * 1000 / st)} m", "Used to make every day's step distance and calories more accurate") }
                }
                ex.route?.let { RouteMap(it) }
            }
        }
        item {
            var minute by remember(ex.id) { mutableStateOf(ex.minuteOfDay) }
            var minutes by remember(ex.id) { mutableStateOf(f0(ex.minutes).replace(",", "")) }
            var kcal by remember(ex.id) { mutableStateOf(ex.claimedKcal?.let { f0(it).replace(",", "") } ?: "") }
            var total by remember(ex.id) { mutableStateOf(ex.claimedType == "TOTAL") }
            var intensity by remember(ex.id) { mutableStateOf(runCatching { Intensity.valueOf(ex.intensity) }.getOrDefault(Intensity.MODERATE)) }
            var useApp by remember(ex.id) { mutableStateOf(ex.useClaimed) }
            var inSteps by remember(ex.id) { mutableStateOf(ex.countedInSteps) }
            AppCard {
                CardTitle("Edit")
                TimeChip(minute, "Started") { minute = it }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Duration", minutes, { minutes = it }, Modifier.weight(1f), suffix = "min")
                    NumField(if (byCamera) "Calories" else "Calories from app", kcal, { kcal = it }, Modifier.weight(1f), suffix = "kcal")
                }
                if (!byCamera) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("App figure is total, not active", Modifier.weight(1f)); Switch(total, { total = it }) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Use the app's figure", Modifier.weight(1f)); Switch(useApp, { useApp = it }, enabled = kcal.isNotBlank()) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Already in my step count", Modifier.weight(1f)); Switch(inSteps, { inSteps = it }) }
                Spacer(Modifier.height(8.dp))
                PillRow(Intensity.entries.map { it.label }, intensity.ordinal) { intensity = Intensity.entries[it] }
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    vm.updateExercise(ex.copy(minuteOfDay = minute, minutes = minutes.toDoubleUk()?.takeIf { it > 0 } ?: ex.minutes,
                        claimedKcal = kcal.toDoubleUk(), claimedType = if (kcal.isNotBlank()) (if (total) "TOTAL" else "ACTIVE") else null,
                        intensity = intensity.name, useClaimed = useApp && kcal.isNotBlank(), countedInSteps = inSteps))
                    vm.message.value = "Workout updated"
                }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp)) { Text("Save changes") }
            }
        }
        if (!byCamera) item {
            AppCard {
                CardTitle("Check with a screenshot", icon = Icons.Rounded.PhotoCamera, tint = OneUi.Purple)
                Note("Pick a screenshot of this workout's summary. Text is read on your phone (nothing is uploaded) and compared with what's recorded here.")
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { pick() }, enabled = !reading, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)) {
                    Text(if (reading) "Reading…" else "Choose screenshot")
                }
                scanError?.let { Text(it, color = OneUi.Orange, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
                scan?.takeIf { it.anything }?.let { s ->
                    Spacer(Modifier.height(10.dp))
                    Text("Found in the screenshot", style = MaterialTheme.typography.titleMedium)
                    s.minutes?.let { KeyValue("Duration", "${f1(it)} min", "Recorded here: ${f0(ex.minutes)} min") }
                    s.activeKcal?.let { KeyValue("Calories", "${f0(it)} kcal", "Recorded here: ${ex.claimedKcal?.let { c -> "${f0(c)} kcal" } ?: "none"}") }
                    s.totalKcal?.let { KeyValue("Total calories", "${f0(it)} kcal") }
                    s.distanceKm?.let { KeyValue("Distance", "${f2(it)} km") }
                    s.avgHr?.let { KeyValue("Average heart rate", "${f0(it)} bpm") }
                    val newE = ex.copy(minutes = s.minutes ?: ex.minutes, claimedKcal = s.activeKcal ?: s.totalKcal ?: ex.claimedKcal,
                        claimedType = if (s.activeKcal != null) "ACTIVE" else if (s.totalKcal != null) "TOTAL" else ex.claimedType,
                        distanceKm = s.distanceKm ?: ex.distanceKm, avgHr = s.avgHr ?: ex.avgHr, verifiedBy = "screenshot ${Dates.uk(Dates.today())}")
                    val after = Exercise.evaluate(body, newE.toInput())
                    after.check?.let { Row(Modifier.padding(top = 8.dp)) { Tag("With these values: ${it.verdict.label.lowercase()}", if (it.verdict == ClaimVerdict.PLAUSIBLE) OneUi.Green else OneUi.Orange) } }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scan = null }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Ignore") }
                        uk.matty77o.leanline.ui.PillButton(onClick = { vm.updateExercise(newE); scan = null; vm.message.value = "Updated from screenshot" }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Apply") }
                    }
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Delete workout", color = OneUi.Red) }
        }
    }
    if (confirmDelete) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete this workout?") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deleteExercise(ex); confirmDelete = false; nav.pop() }) { Text("Delete") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Cancel") } })
}

/** Where the app's figure sits against the expected range. */
@Composable
private fun Bar3(value: Double, low: Double, high: Double) {
    val maxV = maxOf(value, high) * 1.15
    val track = MaterialTheme.colorScheme.surfaceVariant
    val dot = if (value in low..high) OneUi.Green else OneUi.Orange
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), 10f, StrokeCap.Round)
        drawLine(OneUi.Green.copy(alpha = 0.5f), Offset((low / maxV * size.width).toFloat(), y), Offset((high / maxV * size.width).toFloat(), y), 10f, StrokeCap.Round)
        drawCircle(dot, 11f, Offset((value / maxV * size.width).toFloat(), y))
    }
    Row(Modifier.fillMaxWidth()) {
        Text("App: ${f0(value)} kcal", style = MaterialTheme.typography.labelMedium, color = dot, modifier = Modifier.weight(1f))
        Text("Expected ${f0(low)}-${f0(high)}", style = MaterialTheme.typography.labelMedium, color = Muted)
    }
}

@Composable
fun TrackScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val st by WalkTrackerService.state.collectAsState()
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(st.running) { while (st.running) { delay(1000); tick++ } }
    val perms = buildList { add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION); if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) WalkTrackerService.start(ctx)
        else vm.message.value = "Precise location is needed to measure your walk"
    }
    val stride = Stride.get(ctx)
    var homeStatus by remember { mutableStateOf(if (AutoWalkDetection.hasHome(ctx)) "Home location saved on this phone" else "Home location not set") }
    // Android only allows background location to be requested on its own, AFTER foreground location
    // has been granted, so the permissions are asked for one step at a time.
    fun saveHome() {
        LocationServices.getFusedLocationProviderClient(ctx).lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                AutoWalkDetection.saveHomeAndEnable(ctx, loc.latitude, loc.longitude)
                homeStatus = if (AutoWalkDetection.missingStep(ctx) == null) "Home saved privately · automatic walk detection on"
                    else "Home saved. Tap again to finish the remaining permission."
                vm.message.value = homeStatus
            } else homeStatus = "Couldn't get a location. Try again outdoors or with GPS enabled."
        }.addOnFailureListener { homeStatus = "Couldn't read your location: ${it.message}" }
    }
    var nextHomeStep: (() -> Unit)? = null
    val lastAsked = remember { arrayOfNulls<String>(1) } // survives recomposition without triggering one
    val homeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val missing = AutoWalkDetection.missingStep(ctx)
        when {
            missing == null -> saveHome()
            // The step just asked for was refused: stop here rather than asking again in a loop.
            missing == lastAsked[0] -> homeStatus = when (missing) {
                Manifest.permission.ACCESS_FINE_LOCATION -> "Precise location permission is required."
                Manifest.permission.ACTIVITY_RECOGNITION -> "Physical activity permission is needed to notice when you start walking."
                else -> "Background location wasn't allowed. In Settings → Apps → Lemy → Permissions → Location, choose \"Allow all the time\"."
            }
            else -> nextHomeStep?.invoke()
        }
    }
    nextHomeStep = {
        val step = AutoWalkDetection.missingStep(ctx)
        lastAsked[0] = step
        when (step) {
            null -> saveHome()
            Manifest.permission.ACCESS_FINE_LOCATION -> homeLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            else -> {
                if (step == Manifest.permission.ACCESS_BACKGROUND_LOCATION) {
                    homeStatus = "Last step: choose \"Allow all the time\" so walks can start while the app is closed."
                    if (!AutoWalkDetection.hasHome(ctx)) saveHome()
                }
                homeLauncher.launch(arrayOf(step))
            }
        }
    }
    SubPage("GPS walk", { nav.pop() }, "Pairs your route with Health Connect steps") {
        item {
            AppCard {
                CardTitle("Automatic outdoor walks", icon = Icons.Rounded.MyLocation)
                Note("Save your home location once while you're at home. Lemy stores it only on this phone, then starts GPS tracking when it detects walking outside a 150 m home zone.")
                Text(homeStatus, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nextHomeStep?.invoke() },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text(if (AutoWalkDetection.hasHome(ctx)) "Update home location and enable" else "Set home location and enable")
                }
                if (AutoWalkDetection.enabled(ctx)) uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                    AutoWalkDetection.disable(ctx)
                    homeStatus = "Automatic walk detection is off"
                }) { Text("Turn automatic detection off") }
                Note("Android needs background location and physical-activity permission for automatic detection. If Android doesn't grant background location here, allow it in Settings → Apps → Lemy → Permissions.")
            }
        }
        item {
            AppCard {
                val elapsed = st.elapsedMin + tick * 0
                Row {
                    Column(Modifier.weight(1f)) { Text(f2(st.distanceM / 1000), style = MaterialTheme.typography.displaySmall); Text("km", color = Muted) }
                    Column(Modifier.weight(1f)) { Text(f0(elapsed), style = MaterialTheme.typography.displaySmall); Text("min", color = Muted) }
                    Column(Modifier.weight(1f)) { Text(f1(st.speedKmh), style = MaterialTheme.typography.displaySmall); Text("km/h", color = Muted) }
                }
                if (st.running) Note("GPS accuracy ${st.lastAccuracyM?.let { "±${f0(it.toDouble())} m" } ?: "searching…"} · ${st.points} points. You can lock the phone; tracking carries on in the notification.")
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    if (st.running) WalkTrackerService.stop(ctx) else launcher.launch(perms.toTypedArray())
                }, shape = RoundedCornerShape(50), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (st.running) OneUi.Red else MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(60.dp)) {
                    Text(if (st.running) "Stop and save" else "Start walk", style = MaterialTheme.typography.titleMedium)
                }
                st.result?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = OneUi.Green, modifier = Modifier.padding(top = 12.dp)) }
            }
        }
        item {
            AppCard {
                CardTitle("What this adds")
                listOf(
                    "Your real pace gives the walk's intensity (ACSM equation) instead of a guess.",
                    "Lemy asks Health Connect for the steps taken during the walk. Distance ÷ steps = your real stride.",
                    "Your stride then replaces the height-based estimate for every day's step distance and walking calories.",
                    "The walk is saved as a workout but not added on top of your steps, so nothing is counted twice."
                ).forEach { Note("• $it") }
                KeyValue("Stride in use", stride?.let { "${f2(it)} m (from ${Stride.samples(ctx)} walk${if (Stride.samples(ctx) == 1) "" else "s"})" } ?: "height-based estimate")
                if (stride != null) uk.matty77o.leanline.ui.SoftPillButton(onClick = { Stride.reset(ctx); vm.refreshStride() }) { Text("Reset to height-based estimate") }
            }
        }
    }
}
