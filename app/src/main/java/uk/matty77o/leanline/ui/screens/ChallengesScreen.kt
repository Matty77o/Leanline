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
        val mine = LeanDb.get(ctx).dao().daysRange(today - 13, today).associate { it.epochDay to (it.steps ?: 0) }
        members = listOf(Challenges.Member(ChallengeStore.myId(ctx), "You", mine, me = true)) + if (joined) ChallengeStore.others(ctx) else emptyList()
    }
    val hasSync = remember { HouseholdSync.config(ctx) != null }
    SubPage("Household challenges", { nav.pop() }, "Step races with everyone on your household code") {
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
                    Switch(joined, { joined = it; ChallengeStore.setJoined(ctx, it) }, enabled = hasSync)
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
            item {
                AppCard {
                    CardTitle("👟 Today")
                    val t = Challenges.today(members, today); val tTop = t.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
                    t.forEach { Bar("", it.member, it.value, tTop) }
                }
            }
            item {
                AppCard {
                    CardTitle("🔟 10K days this week")
                    Challenges.tenKDays(members, from, to).forEach { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(if (s.member.me) "You" else s.member.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text("${s.value} of 7", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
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
        }
    }
}

@Composable
private fun Bar(place: String, m: Challenges.Member, value: Int, top: Int) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (place.isNotEmpty()) { Text(place, style = MaterialTheme.typography.titleMedium); androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp)) }
            Text(if (m.me) "You" else m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(n(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((value.toFloat() / top).coerceIn(0f, 1f)).clip(RoundedCornerShape(50))
                .background(if (m.me) MaterialTheme.colorScheme.primary else OneUi.Orange))
        }
    }
}
