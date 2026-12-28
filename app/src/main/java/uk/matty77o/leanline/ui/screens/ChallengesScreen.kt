package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.Challenges
import uk.matty77o.leanline.sync.ChallengeStore
import uk.matty77o.leanline.sync.HouseholdSync
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage

private fun n(v: Int) = String.format(java.util.Locale.UK, "%,d", v)

/** Step race, today, 10K days and a team goal with everyone on the same household code. */
@Composable
fun ChallengesScreen() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var joined by remember { mutableStateOf(ChallengeStore.joined(ctx)) }
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var members by remember { mutableStateOf<List<Challenges.Member>>(emptyList()) }
    val today = Dates.today()
    val from = Challenges.weekStart(today); val to = from + 6
    LaunchedEffect(refresh, joined) {
        members = listOf(ChallengeStore.me(ctx, ChallengeStore.myDays(ctx))) + if (joined) ChallengeStore.others(ctx) else emptyList()
    }
    val hasSync = remember { HouseholdSync.config(ctx) != null }
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    var celebrate by remember { mutableStateOf<Pair<Cheer.Kind, String?>?>(null) }
    // Last week's result: a party if you won, a pat on the back if someone else did. Once per week.
    LaunchedEffect(members) {
        if (!joined || members.size < 2) return@LaunchedEffect
        val key = "week_${Challenges.weekStart(today) - 7}"
        val w = Challenges.lastWeekWinner(members, today) ?: return@LaunchedEffect
        if (ChallengeStore.shown(ctx, key)) return@LaunchedEffect
        ChallengeStore.markShown(ctx, key)
        celebrate = (if (w.me) Cheer.Kind.WIN else Cheer.Kind.LOSE) to w.name
    }
    Box(Modifier.fillMaxWidth()) {
    SubPage("Household challenges", { nav.pop() }, "Steps, calories burnt, workouts and more with everyone on your household code") {
        if (!hasSync) item {
            AppCard {
                Text("Set up household sync first", style = MaterialTheme.typography.titleMedium)
                Text("Challenges work between phones with the same household code.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Button(onClick = { nav.push(Route.Connections) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Open household sync") }
            }
        }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Join the challenges", style = MaterialTheme.typography.titleMedium)
                        Text("Shares your daily step totals and first name with your household. Nothing else: no food, weight or health.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(joined, { joined = it; ChallengeStore.setJoined(ctx, it); if (it) celebrate = Cheer.Kind.JOIN to null }, enabled = hasSync)
                }
                if (joined) OutlinedButton(onClick = { scope.launch { status = HouseholdSync.syncNow(ctx); refresh++ } },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Update now") }
                status?.let { Note(it) }
            }
        }
        if (joined) {
            val race = Challenges.race(members, from, to)
            val top = race.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
            if (members.size < 2) item { AppCard { Note("No one else has joined yet. Once someone on your household code switches this on, they'll show up here after the next sync.") } }
            Challenges.lastWeekWinner(members, today)?.let { w -> item { AppCard {
                Text("🏆 Last week's winner: ${if (w.me) "you!" else w.name}", style = MaterialTheme.typography.titleMedium)
            } } }
            item {
                AppCard {
                    CardTitle("🏁 This week's step race", "Mon–Sun")
                    race.forEachIndexed { i, s -> Bar(listOf("🥇", "🥈", "🥉").getOrElse(i) { "${i + 1}." }, s.member, s.value, top) }
                }
            }
            if (!plus) {
                item { PlusLocked(uk.matty77o.leanline.plus.PlusFeature.CHALLENGES, Modifier.padding(horizontal = 14.dp)) }
                item {
                    AppCard {
                        CardTitle("🔒 More challenges with Plus")
                        listOf("🔥 Most calories burnt", "⏱️ Most active minutes", "🗺️ Furthest distance", "🏋️ Most workouts",
                            "👟 Today's duel", "🔟 10K days", "🤝 Team goal", "🏖️ Weekend warrior", "⭐ Best day", "📈 Most improved",
                            "🔥 Streaks", "📅 Two-week race").forEach {
                            Text(it, style = MaterialTheme.typography.bodyLarge, color = Muted, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
            } else {
                item { Board("🔥 Most calories burnt", "From steps and workouts this week, worked out the same way for everyone",
                    Challenges.total(members, Challenges.Metric.BURN, from, to)) { "${n(it)} kcal" } }
                item { Board("⏱️ Most active minutes", "Logged workouts this week", Challenges.total(members, Challenges.Metric.MINUTES, from, to)) { "${n(it)} min" } }
                item { Board("🗺️ Furthest distance", "Walks, runs and rides this week", Challenges.total(members, Challenges.Metric.DISTANCE, from, to)) {
                    String.format(java.util.Locale.UK, "%.1f km", it / 1000.0) } }
                item { Board("🏋️ Most workouts", "Workouts logged this week", Challenges.total(members, Challenges.Metric.WORKOUTS, from, to), bars = false) { "$it" } }
                item { Board("👟 Today's duel", null, Challenges.today(members, today)) { n(it) } }
                item { Board("🔟 10K days this week", "Days at 10,000 steps or more", Challenges.tenKDays(members, from, to), bars = false) { "$it of 7" } }
                item {
                    AppCard {
                        val (total, goal) = Challenges.team(members, from, to)
                        CardTitle("🤝 Team goal", "${n(total)} of ${n(goal)}")
                        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((total.toFloat() / goal).coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(OneUi.Green))
                        }
                        Note(if (total >= goal) "You did it together this week!" else "Everyone's steps added up, aiming for ${n(Challenges.TEAM_PER_PERSON_DAY)} each a day.")
                    }
                }
                item { Board("🏖️ Weekend warrior", "Saturday and Sunday steps", Challenges.weekend(members, today)) { n(it) } }
                item { Board("⭐ Best day", "Each person's biggest day this week", Challenges.bestDay(members, from, to)) { n(it) } }
                item {
                    val imp = Challenges.improved(members, today)
                    if (imp.isEmpty()) AppCard { CardTitle("📈 Most improved"); Note("Shows up once there are steps from last week to compare with.") }
                    else Board("📈 Most improved", "This week so far against the same days last week", imp, bars = false) { (if (it > 0) "+" else "") + "$it%" }
                }
                item { Board("🔥 Streaks", "Days in a row at ${n(Challenges.TEAM_PER_PERSON_DAY)} steps or more", Challenges.streak(members, today), bars = false) {
                    "$it day${if (it == 1) "" else "s"}" } }
                item { Board("📅 Two-week race", "The last 14 days added up", Challenges.fortnight(members, today)) { n(it) } }
            }
        }
    }
    celebrate?.let { (k, who) -> Celebration(k, who) { celebrate = null } }
    }
}

/** A leaderboard card: medals for the top three, with bars when [bars] is on. */
@Composable
private fun Board(title: String, sub: String?, rows: List<Challenges.Standing>, bars: Boolean = true, fmt: (Int) -> String) {
    AppCard {
        CardTitle(title)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
        val top = rows.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
        rows.forEachIndexed { i, s ->
            val medal = if (s.value > 0) listOf("🥇", "🥈", "🥉").getOrElse(i) { "${i + 1}." } else "${i + 1}."
            if (bars) Bar(medal, s.member, s.value, top, fmt(s.value))
            else Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(medal, style = MaterialTheme.typography.titleMedium); androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                Text(if (s.member.me) "You" else s.member.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(fmt(s.value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Bar(place: String, m: Challenges.Member, value: Int, top: Int, label: String = n(value)) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (place.isNotEmpty()) { Text(place, style = MaterialTheme.typography.titleMedium); androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp)) }
            Text(if (m.me) "You" else m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((value.toFloat() / top).coerceIn(0f, 1f)).clip(RoundedCornerShape(50))
                .background(if (m.me) MaterialTheme.colorScheme.primary else OneUi.Orange))
        }
    }
}
