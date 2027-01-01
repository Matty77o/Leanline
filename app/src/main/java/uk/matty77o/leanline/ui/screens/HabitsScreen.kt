package uk.matty77o.leanline.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.Achievements
import uk.matty77o.leanline.engine.DailyExtras
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage

/** Daily habits: some tick themselves from your diary, the rest you tick. Streaks for each. */
object Habits {
    private const val PREFS = "habits"
    data class Custom(val id: String, val emoji: String, val name: String)
    enum class Auto(val emoji: String, val title: String) {
        FIVE("🥦", "5 A Day"), WATER("💧", "Water target"), STEPS("🚶", "10,000 steps"), NO_LATE("🌙", "Nothing after 8pm"),
        PROTEIN("💪", "Protein target"), NO_ALCOHOL("🚫", "Alcohol-free day")
    }
    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun autoOn(ctx: Context): Set<Auto> = p(ctx).getStringSet("auto", null)?.mapNotNull { n -> Auto.entries.firstOrNull { it.name == n } }?.toSet()
        ?: setOf(Auto.FIVE, Auto.WATER, Auto.NO_LATE)
    fun setAuto(ctx: Context, s: Set<Auto>) = p(ctx).edit().putStringSet("auto", s.map { it.name }.toSet()).apply()
    fun custom(ctx: Context): List<Custom> = runCatching { JSONArray(p(ctx).getString("custom", "[]")).let { a ->
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Custom(o.getString("id"), o.getString("emoji"), o.getString("name")) } } } }.getOrDefault(emptyList())
    fun saveCustom(ctx: Context, l: List<Custom>) = p(ctx).edit().putString("custom", JSONArray(l.map { JSONObject().put("id", it.id).put("emoji", it.emoji).put("name", it.name) }).toString()).apply()
    fun ticks(ctx: Context, id: String): Set<Long> = p(ctx).getStringSet("t_$id", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
    fun tick(ctx: Context, id: String, day: Long, on: Boolean) {
        val s = ticks(ctx, id).let { if (on) it + day else it - day }
        p(ctx).edit().putStringSet("t_$id", s.map { it.toString() }.toSet()).apply()
    }
}

@Composable
fun HabitsScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val today = Dates.today()
    var bump by remember { mutableIntStateOf(0) }
    val dash by vm.dashboard.collectAsState()
    val water by vm.water.collectAsState()
    // Days each automatic habit was met, from the last 90 days of the diary.
    val autoDays by produceState(emptyMap<Habits.Auto, Set<Long>>(), dash?.eaten?.kcal, bump) {
        val dao = LeanDb.get(ctx).dao()
        val logs = dao.logsRange(today - 90, today).groupBy { it.epochDay }
        val days = dao.allDays().filter { it.epochDay >= today - 90 }
        val proteinTarget = dash?.targets?.protein ?: 0.0
        fun item(l: uk.matty77o.leanline.data.FoodLogEntity) = DailyExtras.Item(l.name, l.grams)
        value = mapOf(
            Habits.Auto.FIVE to logs.filter { (_, l) -> DailyExtras.fiveADay(l.map(::item)) >= 5 }.keys,
            Habits.Auto.WATER to days.filter { it.totalWaterMl >= water.targetMl }.map { it.epochDay }.toSet(),
            Habits.Auto.STEPS to days.filter { (it.steps ?: 0) >= 10_000 }.map { it.epochDay }.toSet(),
            Habits.Auto.NO_LATE to logs.filter { (d, l) -> l.isNotEmpty() && l.none { it.minuteOfDay >= 20 * 60 } && d < today }.keys,
            Habits.Auto.PROTEIN to logs.filter { (_, l) -> proteinTarget > 0 && l.sumOf { it.protein } >= proteinTarget }.keys,
            Habits.Auto.NO_ALCOHOL to logs.filter { (d, l) -> d < today && l.none { DailyExtras.units(item(it)) != null } }.keys)
    }
    var autoOn by remember { mutableStateOf(Habits.autoOn(ctx)) }
    var custom by remember { mutableStateOf(Habits.custom(ctx)) }
    var adding by remember { mutableStateOf(false) }

    SubPage("Habits", { nav.pop() }, "Small things, every day", look = uk.matty77o.leanline.ui.Tools.Habits) {
        item {
            AppCard {
                CardTitle("Ticks itself")
                Habits.Auto.entries.filter { it in autoOn }.forEach { h ->
                    val days = autoDays[h] ?: emptySet()
                    val s = Achievements.streak(days, today)
                    HabitRow(h.emoji, h.title, today in days, "Streak ${s.current} · best ${s.best}" + if (h == Habits.Auto.NO_LATE || h == Habits.Auto.NO_ALCOHOL) " · counts at midnight" else "", null)
                }
                Note("From your diary, water and steps.")
            }
        }
        item {
            AppCard {
                CardTitle("Your own")
                if (custom.isEmpty()) Text("Add anything: 10 minutes outside, stretch, no fizzy drinks…", color = Muted)
                custom.forEach { c ->
                    val days = remember(bump) { Habits.ticks(ctx, c.id) }
                    val s = Achievements.streak(days, today)
                    HabitRow(c.emoji, c.name, today in days, "Streak ${s.current} · best ${s.best}") { on -> Habits.tick(ctx, c.id, today, on); bump++ }
                }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { adding = true }) { Text("+ Add a habit") }
            }
        }
        item {
            AppCard {
                CardTitle("Choose which tick themselves")
                Habits.Auto.entries.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${h.emoji}  ${h.title}", modifier = Modifier.weight(1f))
                        Switch(h in autoOn, { on -> autoOn = if (on) autoOn + h else autoOn - h; Habits.setAuto(ctx, autoOn) })
                    }
                }
                if (custom.isNotEmpty()) uk.matty77o.leanline.ui.SoftPillButton(onClick = { custom = emptyList(); Habits.saveCustom(ctx, custom) }) { Text("Remove all your own habits", color = Muted) }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var emoji by remember { mutableStateOf("⭐") }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { adding = false }, title = { Text("New habit") },
            text = { Column {
                androidx.compose.material3.TextField(name, { name = it.take(40) }, label = { Text("Habit") }, singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                Row(Modifier.padding(top = 8.dp)) { listOf("⭐", "🌿", "🧘", "📵", "🍎", "🛏️", "🚰", "☀️").forEach { e ->
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { emoji = e }) { Text(e, fontSize = if (e == emoji) 26.sp else 18.sp) } } }
            } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = name.isNotBlank(), onClick = {
                custom = custom + Habits.Custom(java.util.UUID.randomUUID().toString(), emoji, name.trim()); Habits.saveCustom(ctx, custom); adding = false }) { Text("Add") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { adding = false }) { Text("Cancel") } })
    }
}

@Composable
private fun HabitRow(emoji: String, title: String, done: Boolean, sub: String, onTick: ((Boolean) -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 24.sp, modifier = Modifier.padding(end = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (onTick != null) Checkbox(done, { onTick(it) }) else Text(if (done) "✅" else "○", fontSize = 20.sp, color = if (done) OneUi.Green else Muted)
    }
}
