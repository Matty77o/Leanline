package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.engine.Rewards
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage

private fun f0(v: Double) = String.format(java.util.Locale.UK, "%,.0f", v)

/** Today's forfeit: what slipped, the deal, and how it's going. Gone once it's done or cancelled. */
@Composable
fun ForfeitCard(vm: AppViewModel, f: uk.matty77o.leanline.data.RewardsPrefs.Forfeit, steps: Int, passes: Int) {
    val red = OneUi.Red
    AppCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(red.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text("😈", fontSize = 22.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (f.status == Rewards.Status.APPLIED) "Forfeit taken" else "Forfeit", style = MaterialTheme.typography.titleLarge)
                Text(f.reason, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (f.status == Rewards.Status.APPLIED) {
            Text("You didn't reach ${f0(Rewards.FORFEIT_STEPS.toDouble())} steps by 6pm, so ${f0(Rewards.FORFEIT_KCAL)} kcal has come off today's budget. " +
                "It never goes below your safe minimum.", style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("Walk ${f0(Rewards.FORFEIT_STEPS.toDouble())} steps by 6pm, or ${f0(Rewards.FORFEIT_KCAL)} kcal comes off today's budget.",
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { (steps.toFloat() / Rewards.FORFEIT_STEPS).coerceIn(0f, 1f) }, color = red,
                trackColor = red.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
            Text("${f0(steps.toDouble())} / ${f0(Rewards.FORFEIT_STEPS.toDouble())} steps", style = MaterialTheme.typography.bodySmall, color = Muted,
                modifier = Modifier.padding(top = 6.dp))
        }
        if (passes > 0) OutlinedButton(onClick = { vm.usePass() }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text("Use a forfeit pass ($passes)") }
    }
}

/** A slim line on Today: what you've got, tap for the rewards page. */
@Composable
fun RewardsStrip(tokens: Map<Rewards.Kind, Int>) {
    val nav = LocalNav.current
    AppCard(onClick = { nav.push(Route.Rewards) }, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🏆", fontSize = 22.sp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Rewards", style = MaterialTheme.typography.titleMedium)
                Text(Rewards.Kind.entries.joinToString("   ") { "${it.emoji} ${tokens[it] ?: 0}" }, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = Muted)
        }
    }
}

@Composable
fun RewardsScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val r by vm.rewards.collectAsState()
    LaunchedEffect(m.day?.steps, m.baseKcal) { vm.refreshRewards(m.baseKcal, m.day?.steps ?: 0) }
    SubPage("Rewards", { nav.pop() }, "Hard to get. Worth it.") {
        val st = r
        if (st == null) { item { Text("Working it out…", color = Muted, modifier = Modifier.padding(20.dp)) }; return@SubPage }
        st.progress.forEach { p ->
            item(key = p.kind.name) {
                val have = st.tokens[p.kind] ?: 0
                AppCard(padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.kind.emoji, fontSize = 28.sp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.kind.title, style = MaterialTheme.typography.titleLarge)
                            Text(p.kind.how, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Text("× $have", style = MaterialTheme.typography.titleLarge, color = if (have > 0) OneUi.Green else Muted)
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { p.run.toFloat() / p.kind.needs }, color = OneUi.Green,
                        trackColor = OneUi.Green.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                    Text("${p.run} of ${p.kind.needs} days in a row", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
                    when (p.kind) {
                        Rewards.Kind.DAY_OFF -> TakeBreakButton(Modifier.padding(top = 10.dp), have) { vm.startBreak() }
                        Rewards.Kind.TREAT -> if (have > 0) FilledTonalButton(onClick = { vm.useTreat() }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                            Text("Use today: +${f0(Rewards.TREAT_KCAL)} kcal") }
                        Rewards.Kind.PASS -> Text("Use it from a forfeit card to cancel it.", style = MaterialTheme.typography.bodySmall, color = Muted,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        item(key = "forfeits") {
            AppCard(padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("😈 Forfeits", style = MaterialTheme.typography.titleLarge)
                        Text("After a slip (over by ${f0(Rewards.OVER_BY)}+ kcal, nothing logged, or under ${f0(Rewards.LOW_STEPS.toDouble())} steps), " +
                            "the next day you walk ${f0(Rewards.FORFEIT_STEPS.toDouble())} steps by 6pm or lose ${f0(Rewards.FORFEIT_KCAL)} kcal from that day's budget.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(checked = st.forfeitsOn, onCheckedChange = { vm.setForfeitsOn(it) })
                }
                Text("Never during a break, a safety pause or low sugars, or on a day you're told to go gentle. Your budget never drops below your safe minimum.",
                    style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item(key = "note") {
            Text("Break days and safety pauses don't count either way: they never break a run. Everyone starts with one break.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
    }
}
