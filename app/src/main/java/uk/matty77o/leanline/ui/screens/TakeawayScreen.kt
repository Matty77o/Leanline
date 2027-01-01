package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.TakeawayPlan
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TakeawayScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val plans by vm.takeawayPlans.collectAsState()
    val m by vm.dashboard.collectAsState()
    val base = m?.baseKcal ?: 2000.0
    val today = Dates.today()
    var dayIdx by remember { mutableIntStateOf(4) }
    var kcalIdx by remember { mutableIntStateOf(1) }
    val days = (0L..7L).map { today + it }
    val amounts = listOf(600, 900, 1200, 1500)
    fun dayName(d: Long) = when (d) {
        today -> "Today"
        else -> LocalDate.ofEpochDay(d).let { it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK) + " " + it.dayOfMonth }
    }
    SubPage("Takeaway nights", { nav.pop() }, "Plan it, save up for it, enjoy it", look = uk.matty77o.leanline.ui.Tools.TakeawayNight) {
        item {
            AppCard {
                CardTitle("Plan a takeaway")
                Text("Which night?", style = MaterialTheme.typography.labelLarge, color = Muted)
                days.chunked(4).forEachIndexed { row, chunk ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { i, d -> uk.matty77o.leanline.ui.Pill(dayName(d), dayIdx == row * 4 + i, Modifier.weight(1f)) { dayIdx = row * 4 + i } }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text("Roughly how many extra calories?", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 6.dp))
                PillRow(amounts.map { "+$it" }, kcalIdx) { kcalIdx = it }
                val preview = TakeawayPlan.Plan(days[dayIdx], amounts[kcalIdx].toDouble(), today)
                val per = TakeawayPlan.perDaySaving(preview, base)
                val nDays = (preview.day - TakeawayPlan.saveFrom(preview)).toInt()
                Note(if (nDays == 0) "No days left to save up first, so the extra comes out of the rest of the week instead."
                    else "That's ${f0(per)} kcal less on each of the $nDays day(s) before" +
                        (if (TakeawayPlan.covered(preview, base) < preview.extraKcal - 1) ", which covers ${f0(TakeawayPlan.covered(preview, base))} of it (no day drops by more than 15%). The rest comes out of the weekly balance." else "."))
                uk.matty77o.leanline.ui.PillButton(onClick = { vm.planTakeaway(preview.day, preview.extraKcal); vm.message.value = "Takeaway night planned" },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Plan it") }
            }
        }
        val upcoming = plans.filter { it.day >= today }
        if (upcoming.isNotEmpty()) item {
            AppCard {
                CardTitle("Planned")
                upcoming.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("${dayName(p.day)} · +${f0(p.extraKcal)} kcal", style = MaterialTheme.typography.titleMedium)
                            val per = TakeawayPlan.perDaySaving(p, base)
                            Text(if (per > 0) "Saving ${f0(per)} kcal a day until then" else "No build-up days", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.cancelTakeaway(p.day) }) { Text("Cancel") }
                    }
                }
            }
        }
        item { Note("${uk.matty77o.leanline.lemy.LemyName.value} knows about it, so on the night ${uk.matty77o.leanline.lemy.LemyP.theyll} tell you what you've got to play with when you open Uber Eats, Deliveroo or Just Eat.", Modifier.padding(horizontal = 24.dp)) }
    }
}
