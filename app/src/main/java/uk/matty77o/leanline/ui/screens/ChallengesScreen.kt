package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Challenges
import uk.matty77o.leanline.engine.Challenges.Metric
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.sync.ChallengeStore
import uk.matty77o.leanline.sync.HouseholdSync
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.LemyIcon
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.SubPage

private fun n(v: Int) = String.format(java.util.Locale.UK, "%,d", v)

/** One challenge: its leaderboard and how to show a value. [waiting] replaces the board when it can't be scored yet. */
private class Ch(val emoji: String, val title: String, val sub: String, val rows: List<Challenges.Standing>,
                 val fmt: (Int) -> String, val bars: Boolean = true, val waiting: String? = null) {
    /** Someone's ahead (no lead when everyone's on the same number). */
    val leader: Challenges.Member? get() = if (waiting != null || rows.size < 2 || rows[0].value == rows[1].value || rows[0].value <= 0) null else rows[0].member
}

/** Everyone gets a colour: you in the app's colour, others in warm colours. */
@Composable
private fun colourOf(m: Challenges.Member, members: List<Challenges.Member>): Color =
    if (m.me) MaterialTheme.colorScheme.primary
    else listOf(OneUi.Orange, OneUi.Pink, OneUi.Teal, OneUi.Purple)[(members.filter { !it.me }.indexOf(m)).coerceAtLeast(0) % 4]

private fun nameOf(m: Challenges.Member) = if (m.me) "You" else m.name

/** Step race (free) and twelve more with Plus, for everyone on the same household code. */
@Composable
fun ChallengesScreen() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var joined by remember { mutableStateOf(ChallengeStore.joined(ctx)) }
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var members by remember { mutableStateOf<List<Challenges.Member>>(emptyList()) }
    var open by remember { mutableStateOf<Ch?>(null) }
    val today = Dates.today()
    val from = Challenges.weekStart(today); val to = from + 6
    val dayNo = (today - from).toInt()   // 0 = Monday
    // Where the challenges are: your household, a friend group, or both (switch between them).
    val hasHouse = remember(refresh) { HouseholdSync.config(ctx) != null }
    val hasFriends = remember(refresh) { uk.matty77o.leanline.sync.FriendSync.config(ctx) != null }
    val hasSync = hasHouse || hasFriends
    var friendsView by remember { mutableStateOf(false) }
    val showFriends = hasFriends && (friendsView || !hasHouse)
    LaunchedEffect(refresh, joined, showFriends) {
        members = listOf(ChallengeStore.me(ctx, ChallengeStore.myDays(ctx))) +
            if (joined) ChallengeStore.others(ctx, if (showFriends) ChallengeStore.FRIENDS else ChallengeStore.HOUSEHOLD) else emptyList()
    }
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

    val race = Challenges.race(members, from, to)
    val more = listOf(
        Ch("🔥", "Calories burnt", "From steps and workouts this week, worked out the same way for everyone",
            Challenges.total(members, Metric.BURN, from, to), { "${n(it)} kcal" }),
        Ch("⏱️", "Active minutes", "Logged workouts this week", Challenges.total(members, Metric.MINUTES, from, to), { "${n(it)} min" }),
        Ch("🗺️", "Distance", "Walks, runs and rides this week", Challenges.total(members, Metric.DISTANCE, from, to),
            { String.format(java.util.Locale.UK, "%.1f km", it / 1000.0) }),
        Ch("🏋️", "Workouts", "Workouts logged this week", Challenges.total(members, Metric.WORKOUTS, from, to), { "$it" }, bars = false),
        Ch("👟", "Today's duel", "Steps so far today", Challenges.today(members, today), { n(it) }),
        Ch("🔟", "10K days", "Days at 10,000 steps or more this week", Challenges.tenKDays(members, from, to), { "$it of 7" }, bars = false),
        Ch("🏖️", "Weekend warrior", "Saturday and Sunday steps", Challenges.weekend(members, today), { n(it) },
            waiting = if (dayNo < 5) "Starts Saturday" else null),
        Ch("⭐", "Best day", "Each person's biggest day this week", Challenges.bestDay(members, from, to), { n(it) }),
        Ch("📈", "Most improved", "This week's finished days against the same days last week", Challenges.improved(members, today),
            { (if (it > 0) "+" else "") + "$it%" }, bars = false, waiting = if (dayNo == 0) "Starts tomorrow" else null),
        Ch("🔥", "Streaks", "Days in a row at ${n(Challenges.TEAM_PER_PERSON_DAY)} steps or more", Challenges.streak(members, today),
            { "$it day${if (it == 1) "" else "s"}" }, bars = false),
        Ch("📅", "Two-week race", "The last 14 days added up", Challenges.fortnight(members, today), { n(it) }),
    )
    val stepRace = Ch("🏁", "Step race", "Most steps Monday to Sunday", race, { n(it) })
    val (teamTotal, teamGoal) = Challenges.team(members, from, to)

    Box(Modifier.fillMaxWidth()) {
    SubPage("Challenges", { nav.pop() }, if (joined) "Week ${java.time.LocalDate.ofEpochDay(from).let { "of ${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)}" }}, day ${dayNo + 1} of 7"
        else "Steps, calories burnt, workouts and more with your household or friends") {
        if (!hasSync) item {
            AppCard {
                Text("Who do you want to race?", style = MaterialTheme.typography.titleMedium)
                Text("Race the people you live with through household sync, or start a friend group below for anyone else.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                OutlinedButton(onClick = { nav.push(Route.Connections) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Set up household sync") }
            }
        }
        if (!hasSync) item { FriendGroupCard(onJoined = { joined = true; refresh++; celebrate = Cheer.Kind.JOIN to null }, onChanged = { refresh++ }) }
        if (joined && hasHouse && hasFriends) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uk.matty77o.leanline.ui.Pill("🏠 Household", !showFriends, Modifier.weight(1f)) { friendsView = false }
                uk.matty77o.leanline.ui.Pill("👫 Friends", showFriends, Modifier.weight(1f)) { friendsView = true }
            }
        }
        if (!joined && hasSync) item { JoinCard(hasSync) { joined = true; ChallengeStore.setJoined(ctx, true); celebrate = Cheer.Kind.JOIN to null } }

        if (joined) {
            // The week at a glance: who's leading the most challenges.
            item { Scoreboard(members, (if (plus) more else emptyList()) + stepRace, Challenges.lastWeekWinner(members, today)) }
            if (members.size < 2) item { AppCard { Note(if (showFriends) "No friends here yet. Tap \"Invite a friend\" below and send them the invite."
                else "No one else has joined yet. Once someone on your household code switches challenges on, they'll show up here after the next sync.") } }
            item { RaceCard(stepRace, members) }
            item { TeamCard(teamTotal, teamGoal, members.size) }
            item { SectionLabel(if (plus) "More challenges" else "More challenges with Plus") }
            if (!plus) item { PlusLocked(uk.matty77o.leanline.plus.PlusFeature.CHALLENGES, Modifier.padding(horizontal = 14.dp)) }
            more.chunked(2).forEach { pair ->
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { c -> Tile(c, members, locked = !plus, Modifier.weight(1f)) { if (plus) open = c else nav.push(Route.Plus(uk.matty77o.leanline.plus.PlusFeature.CHALLENGES)) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (hasHouse && hasFriends) "Sharing with your household and friends" else if (hasFriends) "Sharing with your friend group" else "Sharing with your household",
                                style = MaterialTheme.typography.titleSmall)
                            Text("Daily steps, calories burnt from activity, workout minutes, distance and workouts, with your first name. Never food, weight or health.",
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(true, { joined = false; ChallengeStore.setJoined(ctx, false) })
                    }
                    OutlinedButton(onClick = { syncing = true; scope.launch {
                        status = listOfNotNull(if (hasHouse) HouseholdSync.syncNow(ctx) else null, if (hasFriends) uk.matty77o.leanline.sync.FriendSync.syncNow(ctx) else null).joinToString("\n")
                        syncing = false; refresh++ } }, enabled = !syncing,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (syncing) "Updating…" else "Update now") }
                    status?.let { Note(it) }
                }
            }
        }
        if (hasSync) item { FriendGroupCard(onJoined = { joined = true; refresh++; celebrate = Cheer.Kind.JOIN to null }, onChanged = { refresh++ }) }
    }
    open?.let { c -> ChallengeSheet(c, members) { open = null } }
    celebrate?.let { (k, who) -> Celebration(k, who) { celebrate = null } }
    }
}

@Composable
private fun JoinCard(hasSync: Boolean, onJoin: () -> Unit) {
    AppCard(padding = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LemyIcon(84.dp, mood = Mood.CHEEKY, headOnly = false)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Fancy a race?", style = MaterialTheme.typography.headlineSmall)
                Text("A weekly step race with your household or friends, and twelve more challenges with Plus.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Note("Joining shares your daily steps, calories burnt from activity, workout minutes, distance and workouts, with your first name. Never food, weight or health.")
        Button(onClick = onJoin, enabled = hasSync, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("Join the challenges", fontSize = 16.sp) }
    }
}

/** Head-to-head: how many challenges each person is leading this week. */
@Composable
private fun Scoreboard(members: List<Challenges.Member>, all: List<Ch>, lastWinner: Challenges.Member?) {
    val leads = members.associateWith { m -> all.count { it.leader == m } }
    val ranked = members.sortedByDescending { leads[it] ?: 0 }
    val top = ranked.firstOrNull()
    val ahead = top != null && ranked.size > 1 && (leads[top] ?: 0) > (leads[ranked[1]] ?: 0)
    val grad = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
    Surface(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), shape = RoundedCornerShape(32.dp), color = Color.Transparent) {
        Column(Modifier.background(grad).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("This week", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                    Text(when {
                        members.size < 2 -> "Waiting for a rival"
                        !ahead -> "Neck and neck"
                        top!!.me -> "You're winning!"
                        else -> "${top!!.name}'s ahead"
                    }, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                LemyIcon(64.dp, mood = if (ahead && top?.me == true) Mood.PROUD else if (ahead) Mood.SURPRISED else Mood.CHEEKY, headOnly = true)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ranked.take(4).forEach { m ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.16f)).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                            Text(nameOf(m).take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Text("${leads[m] ?: 0}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                        Text(nameOf(m), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Text("Challenges led" + (lastWinner?.let { " · Last week's step race: ${if (it.me) "you won 🏆" else "${it.name} won"}" } ?: ""),
                color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** The free weekly step race, big. */
@Composable
private fun RaceCard(c: Ch, members: List<Challenges.Member>) {
    AppCard(padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.emoji, fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(c.title, style = MaterialTheme.typography.titleLarge)
                Text(c.sub, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        val top = c.rows.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
        c.rows.forEachIndexed { i, s -> Lane(i, s, top, colourOf(s.member, members), c.fmt(s.value), big = true) }
        if (c.rows.size >= 2 && c.rows[0].value > c.rows[1].value) {
            val gap = c.rows[0].value - c.rows[1].value
            Note(if (c.rows[0].member.me) "You're ${n(gap)} steps ahead. Keep going!" else "${n(gap)} steps behind ${c.rows[0].member.name}. A walk would sort that.")
        }
    }
}

@Composable
private fun TeamCard(total: Int, goal: Int, people: Int) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🤝", fontSize = 24.sp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Team goal", style = MaterialTheme.typography.titleMedium)
                Text(if (people < 2) "Everyone's steps added up" else "All $people of you, together", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Text("${(total * 100L / goal.coerceAtLeast(1)).coerceAtMost(999)}%", style = MaterialTheme.typography.titleLarge, color = OneUi.Green, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(14.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((total.toFloat() / goal).coerceIn(0.02f, 1f)).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(OneUi.Teal, OneUi.Green))))
        }
        Text(if (total >= goal) "You did it together this week! 🎉" else "${n(total)} of ${n(goal)} steps, aiming for ${n(Challenges.TEAM_PER_PERSON_DAY)} each a day",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
    }
}

/** A compact challenge: who's leading, with everyone's share. Tap for the full board. */
@Composable
private fun Tile(c: Ch, members: List<Challenges.Member>, locked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.heightIn(min = 132.dp).clip(RoundedCornerShape(26.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.emoji, fontSize = 22.sp)
                Spacer(Modifier.weight(1f))
                if (locked) Text("🔒", fontSize = 14.sp)
                else c.leader?.let { l -> Text(if (l.me) "You lead" else "${l.name} leads", style = MaterialTheme.typography.labelMedium,
                    color = colourOf(l, members), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Text(c.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            when {
                locked -> Text("Part of Plus", style = MaterialTheme.typography.bodySmall, color = Muted)
                c.waiting != null -> Text(c.waiting, style = MaterialTheme.typography.bodySmall, color = Muted)
                c.rows.all { it.value == 0 } -> Text("No one yet", style = MaterialTheme.typography.bodySmall, color = Muted)
                else -> c.rows.take(3).forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(colourOf(s.member, members)))
                        Spacer(Modifier.width(6.dp))
                        Text(nameOf(s.member), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.fmt(s.value), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** The full board for one challenge. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ChallengeSheet(c: Ch, members: List<Challenges.Member>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.emoji, fontSize = 30.sp); Spacer(Modifier.width(12.dp))
                Column { Text(c.title, style = MaterialTheme.typography.headlineSmall); Text(c.sub, style = MaterialTheme.typography.bodyMedium, color = Muted) }
            }
            Spacer(Modifier.height(16.dp))
            if (c.waiting != null) Text(c.waiting, style = MaterialTheme.typography.bodyLarge, color = Muted)
            else {
                val top = c.rows.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
                c.rows.forEachIndexed { i, s -> Lane(i, s, top, colourOf(s.member, members), c.fmt(s.value), big = true, bar = c.bars) }
            }
        }
    }
}

/** One person's line: place, name, value and (optionally) a bar. */
@Composable
private fun Lane(i: Int, s: Challenges.Standing, top: Int, colour: Color, label: String, big: Boolean = false, bar: Boolean = true) {
    Column(Modifier.fillMaxWidth().padding(vertical = if (big) 7.dp else 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val medal = if (s.value > 0) listOf("🥇", "🥈", "🥉").getOrNull(i) else null
            Box(Modifier.size(32.dp).clip(CircleShape).background(colour.copy(alpha = 0.18f)).border(2.dp, colour, CircleShape), contentAlignment = Alignment.Center) {
                Text(medal ?: nameOf(s.member).take(1), fontSize = if (medal != null) 16.sp else 14.sp, fontWeight = FontWeight.Bold, color = colour)
            }
            Spacer(Modifier.width(10.dp))
            Text(nameOf(s.member), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (bar) Box(Modifier.fillMaxWidth().padding(start = 42.dp, top = 6.dp).height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((s.value.toFloat() / top).coerceIn(0.02f, 1f)).clip(RoundedCornerShape(50)).background(colour))
        }
    }
}
