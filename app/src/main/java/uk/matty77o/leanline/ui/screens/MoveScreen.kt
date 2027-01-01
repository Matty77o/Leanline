package uk.matty77o.leanline.ui.screens

import uk.matty77o.leanline.ui.bouncyClick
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Ring
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.Stat
import uk.matty77o.leanline.ui.TabPage
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toInput

/** One workout row on the Move tab. */
data class MoveWorkout(val id: Long, val type: ExerciseType, val title: String, val detail: String, val kcal: Double, val inStepsKcal: Double? = null,
    /** Share of the energy from fat (the rest from carbohydrate), for showing fat or sugar burnt. */ val fatShare: Double = 0.4)

/** Everything the Move tab shows, so it can be drawn (and screenshot-tested) without the database. */
data class MoveData(
    val steps: Int?, val stepsGoal: Int, val stepsSource: String?, val distanceKm: Double?,
    val activeKcal: Double,
    val today: List<MoveWorkout>,
    val weekDays: Int, val weekMinutes: Double, val weekKcal: Double,
    val hourlyOn: Boolean, val lockOn: Boolean, val lockNext: String?,
    /** Today's part of the personal exercise plan. */
    val planHeadline: String? = null, val planToday: String? = null,
    /** The big ring's metric: fat, carbs or sugar show grams burnt instead of calories. */
    val focus: uk.matty77o.leanline.engine.TodayRings.Metric? = null,
    val weekFatShare: Double = 0.4,
    val exercisePaused: Boolean = false,
    val suspensionEndsAtMs: Long? = null,
    val breakEndsAtMs: Long? = null,
    /** "🎅 Christmas Day" on a feast day: exercise is off for the day. */
    val feast: String? = null,
    val tailor: uk.matty77o.leanline.engine.MoveTailor.Plan = uk.matty77o.leanline.engine.MoveTailor.PLAIN,
    val breaksLeft: Int = 1
)

/** GPS walks folded into the Google Fit / Health Connect walk they sit inside (see WalkGroups). */
fun walkGroups(list: List<uk.matty77o.leanline.data.ExerciseEntity>): Map<Long, List<Long>> =
    uk.matty77o.leanline.engine.WalkGroups.group(list.map { e ->
        val t = runCatching { ExerciseType.valueOf(e.type) }.getOrNull()
        uk.matty77o.leanline.engine.WalkGroups.W(e.id, e.epochDay, e.minuteOfDay, e.minutes, e.source == "Lemy GPS", t?.stepBased == true)
    })

@Composable
fun MoveScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val todayEx by vm.todayExercises.collectAsState()
    val recent by vm.recentExercises.collectAsState()
    val seizureEvents by vm.seizureEvents.collectAsState()
    val seizureEnd by vm.seizureRestrictionEndMs.collectAsState()
    val breakEnd by vm.breakEndMs.collectAsState()
    val seizurePaused = System.currentTimeMillis() < seizureEnd
    val onBreak = System.currentTimeMillis() < breakEnd && !seizurePaused
    val feastToday = uk.matty77o.leanline.engine.FeastDays.on(Dates.today()).takeIf { !seizurePaused && !onBreak }
    val exercisePaused = seizurePaused || onBreak || feastToday != null
    val tailor by vm.moveTailor.collectAsState()
    val rewardsNow by vm.rewards.collectAsState()
    val breaksLeft = rewardsNow?.tokens?.get(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF) ?: vm.tokens(uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF)
    androidx.compose.runtime.LaunchedEffect(m) { vm.refreshMoveTailor() }
    var editSteps by remember { mutableStateOf(false) }
    if (editSteps) StepsSleepDialog(vm, m.day, Dates.today()) { editSteps = false }
    val body = m.metabolic.body(m.trendKg)
    val monday = java.time.LocalDate.ofEpochDay(Dates.today()).with(java.time.DayOfWeek.MONDAY).toEpochDay()
    val todayGroups = walkGroups(todayEx)
    val week = recent.filter { it.epochDay >= monday }.let { w -> val hide = uk.matty77o.leanline.engine.WalkGroups.hidden(walkGroups(w)); w.filter { it.id !in hide } }
    fun typeOf(t: String) = runCatching { ExerciseType.valueOf(t) }.getOrDefault(ExerciseType.HOME_WORKOUT)
    val lockNext = uk.matty77o.leanline.lock.LockPrefs.nextAt(ctx).takeIf { it > System.currentTimeMillis() }?.let {
        val z = java.time.Instant.ofEpochMilli(it).atZone(Dates.zone)
        (if (z.toLocalDate().toEpochDay() == Dates.today()) "today " else "tomorrow ") + Dates.time(z.hour * 60 + z.minute)
    }
    val plan = androidx.compose.runtime.remember(m.profile.health, m.profile.typicalSteps, exercisePaused) {
        if (exercisePaused) null else uk.matty77o.leanline.engine.ExercisePlanner.plan(m.profile.healthProfile(), m.profile.usesInsulin, m.profile.typicalSteps) }
    val d = MoveData(
        m.day?.steps, 10_000, m.day?.stepsSource, m.day?.distanceKm, m.activeKcal,
        todayEx.filter { it.id !in uk.matty77o.leanline.engine.WalkGroups.hidden(todayGroups) }.map { e ->
            val r = Exercise.evaluate(body, e.toInput())
            // GPS walks were named after their pace ("≈ 3.0 MET from pace"): call them what they are.
            val gps = e.notes.startsWith("≈") && e.notes.contains("MET")
            val title = if (gps) "GPS walk" + (e.distanceKm?.takeIf { it > 0.05 }?.let { String.format(java.util.Locale.UK, " · %.1f km", it) } ?: "")
                else e.notes.takeIf { it.isNotBlank() } ?: typeOf(e.type).label
            val inside = todayGroups[e.id].orEmpty().mapNotNull { id -> todayEx.firstOrNull { it.id == id } }
            val km = inside.sumOf { it.distanceKm ?: 0.0 }
            val source = if (inside.isEmpty()) e.source else e.source + " + GPS" + (if (km > 0.05) String.format(java.util.Locale.UK, " %.1f km", km) else "")
            MoveWorkout(e.id, typeOf(e.type), title, "${Dates.time(e.minuteOfDay)} · ${f0(e.minutes)} min · $source",
                if (r.counted) r.netKcal else 0.0, inStepsKcal = if (!r.counted && e.countedInSteps) r.netKcal else null,
                fatShare = uk.matty77o.leanline.engine.FuelBurn.fatShare(runCatching { uk.matty77o.leanline.engine.Intensity.valueOf(e.intensity) }.getOrNull()))
        },
        week.map { it.epochDay }.toSet().size, week.sumOf { it.minutes },
        week.map { Exercise.evaluate(body, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal },
        uk.matty77o.leanline.move.MoveReminder.enabled(ctx), uk.matty77o.leanline.lock.LockPrefs.enabled(ctx), lockNext, planHeadline = plan?.headline,
        focus = uk.matty77o.leanline.ui.RingPrefs.load(ctx).collectAsState().value.hero,
        weekFatShare = week.map { Exercise.evaluate(body, it.toInput()) to it }.filter { it.first.counted }.let { l ->
            val tot = l.sumOf { it.first.netKcal }; if (tot <= 0) 0.4 else l.sumOf { it.first.netKcal * uk.matty77o.leanline.engine.FuelBurn.fatShare(runCatching { uk.matty77o.leanline.engine.Intensity.valueOf(it.second.intensity) }.getOrNull()) } / tot },
        planToday = plan?.days?.getOrNull(java.time.LocalDate.ofEpochDay(Dates.today()).dayOfWeek.value - 1)?.let { day -> "${day.title} · " + day.items.joinToString(", ") { it.name.substringBefore(" (") } })
    MoveContent(d.copy(exercisePaused = exercisePaused, suspensionEndsAtMs = seizureEnd.takeIf { seizurePaused }, breakEndsAtMs = breakEnd.takeIf { onBreak }, feast = feastToday?.let { "${it.emoji} ${it.name}" }, tailor = tailor, breaksLeft = breaksLeft),
        onBreak = { vm.startBreak() }, onEndBreak = { vm.endBreak() },
        onSteps = { editSteps = true },
        onAdd = { nav.push(Route.AddExercise(Dates.today())) },
        onWalk = { nav.push(Route.Track) },
        onEarn = { nav.push(Route.NeedMore) },
        onWorkout = { nav.push(Route.ExerciseDetail(it)) },
        onRemoveWorkout = { vm.deleteExerciseByIdWithUndo(it) },
        onHourly = { nav.push(Route.Reminders) },
        onLock = { nav.push(Route.Lemy) },
        onPlan = { nav.push(Route.Strength) },
        onDance = { nav.push(Route.Dance) })
}

@Composable
fun MoveContent(d: MoveData, onSteps: () -> Unit, onAdd: () -> Unit, onWalk: () -> Unit, onEarn: () -> Unit,
                onWorkout: (Long) -> Unit, onHourly: () -> Unit, onLock: () -> Unit, onPlan: () -> Unit = {}, onDance: () -> Unit = {},
                onBreak: () -> Unit = {}, onEndBreak: () -> Unit = {}, onRemoveWorkout: ((Long) -> Unit)? = null) {
    TabPage("Move", "Steps, workouts and ${uk.matty77o.leanline.lemy.LemyName.value}'s challenges") {
        d.breakEndsAtMs?.let { end -> item(key = "break") { BreakCard(end, onEndBreak) } }
        if (!d.exercisePaused && d.tailor.tailored) item(key = "tailor") { TailorCard(d.tailor) }
        d.feast?.let { f -> item(key = "feast") {
            AppCard(padding = 18.dp) {
                Text("$f: the day off", style = MaterialTheme.typography.titleMedium)
                Text("No exercise, exercise lock, hourly move alarm or nudges today. It all comes back once the holidays are over, with a bit more moving to burn them off.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        } }
        if (d.exercisePaused && d.breakEndsAtMs == null && d.feast == null) item(key = "exercise_paused") {
            AppCard(padding = 16.dp) {
                Text("Exercise and programmes are paused", style = MaterialTheme.typography.titleMedium, color = OneUi.Red)
                Text("Your reported seizure triggered a full 48-hour precaution. The restriction ends at " + (d.suspensionEndsAtMs?.let { java.time.Instant.ofEpochMilli(it).atZone(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", java.util.Locale.UK)) } ?: "the recorded expiry time") + ".", style = MaterialTheme.typography.bodyMedium)
                Text("This is not medical clearance. Seek medical advice before returning to exercise.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        if (!d.exercisePaused && d.planHeadline != null) item(key = "plan") {
            AppCard(onClick = onPlan) {
                Text("🏋️ ${d.planHeadline}", style = MaterialTheme.typography.titleMedium)
                d.planToday?.let { Text("Today: $it", style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
        }
        item {
            AppCard(onClick = onSteps) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((d.steps ?: 0).toDouble() / d.stepsGoal, 132.dp, 14.dp, OneUi.Orange, track = OneUi.Orange.copy(alpha = 0.16f)) {
                        Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = OneUi.Orange, modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.steps?.let { f0(it.toDouble()) } ?: "-", style = MaterialTheme.typography.displaySmall)
                        Text("of ${f0(d.stepsGoal.toDouble())} steps", style = MaterialTheme.typography.bodyLarge, color = Muted)
                        Text(listOfNotNull(d.distanceKm?.let { String.format(java.util.Locale.UK, "%.1f km", it) }, (uk.matty77o.leanline.engine.FuelBurn.text(d.focus, d.activeKcal, uk.matty77o.leanline.engine.FuelBurn.STEPS_FAT_SHARE)?.let { "$it burnt" } ?: "${f0(d.activeKcal)} active kcal"),
                            d.stepsSource?.let { "from $it" } ?: "tap to enter").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        if (!d.exercisePaused) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Action(Icons.Rounded.FitnessCenter, OneUi.Blue, "Log a\nworkout", Modifier.weight(1f), onAdd)
                Action(Icons.Rounded.MyLocation, OneUi.Green, "GPS\nwalk", Modifier.weight(1f), onWalk)
                Action(Icons.Rounded.MusicNote, OneUi.Pink, "Dance\nworkout", Modifier.weight(1f), onDance)
                Action(Icons.Rounded.Bolt, OneUi.Red, "Earn\ncalories", Modifier.weight(1f), onEarn)
            }
        }
        item {
            AppCard {
                CardTitle("Today's workouts", if (d.today.isEmpty()) null else
                    (d.today.filter { it.kcal > 0 }.mapNotNull { uk.matty77o.leanline.engine.FuelBurn.grams(d.focus, it.kcal, it.fatShare) }.takeIf { uk.matty77o.leanline.engine.FuelBurn.word(d.focus) != null }?.sum()
                        ?.let { "≈" + (if (it < 10) String.format(java.util.Locale.UK, "%.1f", it) else f0(it)) + " g " + uk.matty77o.leanline.engine.FuelBurn.word(d.focus) } ?: "${f0(d.today.sumOf { it.kcal })} kcal"))
                uk.matty77o.leanline.engine.FuelBurn.note(d.focus)?.let { if (d.today.isNotEmpty()) Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
                if (d.today.isEmpty()) Text(if (d.exercisePaused) "No new workouts can be started during this safety pause. Your previous workout records remain available." else "Nothing yet. ${uk.matty77o.leanline.lemy.LemyName.value}'s lock reps and quick burns land here automatically.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                d.today.forEach { w -> androidx.compose.runtime.key(w.id) {
                    // Swipe left to remove (with Undo), right to open it.
                    val rowContent: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onWorkout(w.id) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(OneUi.Blue.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Icon(w.type.icon, null, tint = OneUi.Blue)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(w.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(w.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        // Walks already count through your steps, so their calories aren't added twice: show them, marked as in your steps.
                        if (w.inStepsKcal != null) Column(horizontalAlignment = Alignment.End) {
                            Text(uk.matty77o.leanline.engine.FuelBurn.text(d.focus, w.inStepsKcal, w.fatShare) ?: "≈${f0(w.inStepsKcal)} kcal", style = MaterialTheme.typography.titleMedium, color = Muted)
                            Text("in your steps", style = MaterialTheme.typography.labelSmall, color = Muted)
                        } else uk.matty77o.leanline.engine.FuelBurn.text(d.focus, w.kcal, w.fatShare)?.let { g ->
                            Column(horizontalAlignment = Alignment.End) {
                                Text(g, style = MaterialTheme.typography.titleMedium)
                                Text("${f0(w.kcal)} kcal", style = MaterialTheme.typography.labelSmall, color = Muted)
                            }
                        } ?: Text("${f0(w.kcal)} kcal", style = MaterialTheme.typography.titleMedium)
                    }
                    }
                    if (onRemoveWorkout != null) uk.matty77o.leanline.ui.SwipeRow(onRemove = { onRemoveWorkout(w.id) }, onEdit = { onWorkout(w.id) }, editLabel = "Open") { rowContent() }
                    else rowContent()
                } }
            }
        }
        item {
            AppCard {
                CardTitle("This week")
                Row {
                    Stat("active days", "${d.weekDays}", Modifier.weight(1f), OneUi.Green)
                    Stat("minutes", f0(d.weekMinutes), Modifier.weight(1f))
                    val wg = uk.matty77o.leanline.engine.FuelBurn.grams(d.focus, d.weekKcal, d.weekFatShare)
                    if (wg != null) Stat("g ${uk.matty77o.leanline.engine.FuelBurn.word(d.focus)} burnt", "≈" + f0(wg), Modifier.weight(1f), OneUi.Orange)
                    else Stat("kcal burnt", f0(d.weekKcal), Modifier.weight(1f), OneUi.Orange)
                }
            }
        }
        if (!d.exercisePaused) item {
            AppCard(padding = 8.dp) {
                Toggle(Icons.Rounded.Alarm, OneUi.Orange, "Hourly move alarm", if (d.hourlyOn) "On · every hour" else "Off", onHourly)
                Toggle(Icons.Rounded.Lock, OneUi.Purple, "${uk.matty77o.leanline.lemy.LemyName.value}'s exercise lock", if (d.lockOn) (d.lockNext?.let { "On · next about $it" } ?: "On") else "Off", onLock)
            }
        }
        // Only relevant once the lock or the hourly alarm is on.
        if (!d.exercisePaused && (d.hourlyOn || d.lockOn)) item { uk.matty77o.leanline.ui.screens.HomeOnlyCard(onSetHome = onWalk) }
        if (!d.exercisePaused) item(key = "take_break") { TakeBreakButton(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), d.breaksLeft, onBreak) }
    }
}

@Composable
private fun Action(icon: ImageVector, tint: Color, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).bouncyClick(onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint)
        }
        Spacer(Modifier.height(8.dp))
        uk.matty77o.leanline.ui.FitText(label, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Toggle(icon: ImageVector, tint: Color, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = Muted)
    }
}
