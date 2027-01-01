package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.lemy.LemyChains
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0

/** Eating out: a chain's official menu, sorted by what fits the calories you've got left today. */
@Composable
fun RestaurantScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val chains = remember { LemyChains.all(ctx).filter { it.items.isNotEmpty() }.sortedBy { it.name.lowercase() } }
    var chain by remember { mutableStateOf<uk.matty77o.leanline.lemy.Chain?>(null) }
    var q by remember { mutableStateOf("") }
    val left = (m.targets.kcal - m.eaten.kcal)
    SubPage(chain?.name ?: "Eating out", { if (chain != null) { chain = null; q = "" } else nav.pop() },
        "${f0(left.coerceAtLeast(0.0))} kcal left today", look = uk.matty77o.leanline.ui.Tools.EatingOut) {
        item {
            androidx.compose.material3.TextField(q, { q = it }, singleLine = true, shape = RoundedCornerShape(50), leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(if (chain == null) "Search restaurants or dishes" else "Search ${chain!!.name}") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
        }
        val c = chain
        if (c == null && q.isBlank()) {
            item {
                AppCard {
                    CardTitle("Restaurants")
                    chains.forEach { ch ->
                        Row(Modifier.fillMaxWidth().clickable { chain = ch }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(ch.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            val fits = ch.items.count { it.kcal <= left }
                            Text(if (left > 0) "$fits under ${f0(left)} kcal" else "${ch.items.size} items", color = Muted, style = MaterialTheme.typography.bodySmall)
                            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Muted, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        } else {
            val words = q.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
            val pool = (c?.let { listOf(it) } ?: chains).flatMap { ch -> ch.items.map { ch to it } }
                .filter { (ch, it) -> words.all { w -> (it.name + " " + ch.name).lowercase().contains(w) } }
            val (fit, over) = pool.partition { it.second.kcal <= left }
            item {
                AppCard {
                    CardTitle("Fits what's left (${fit.size})")
                    if (fit.isEmpty()) Text("Nothing here fits the ${f0(left.coerceAtLeast(0.0))} kcal left today.", color = Muted)
                    fit.sortedByDescending { it.second.kcal }.take(40).forEach { (ch, it) -> ItemRow(vm, ch.name, it.name, it.kcal, left, true, c == null) }
                }
            }
            if (over.isNotEmpty()) item {
                AppCard {
                    CardTitle("Over what's left (${over.size})")
                    over.sortedBy { it.second.kcal }.take(30).forEach { (ch, it) -> ItemRow(vm, ch.name, it.name, it.kcal, left, false, c == null) }
                }
            }
            item { Note("Official calories from each chain (${c?.source ?: "their own lists"}). Calories only, so carbs and the rest aren't counted. Menus change, so the menu in front of you wins.",
                Modifier.padding(horizontal = 24.dp)) }
        }
    }
}

@Composable
private fun ItemRow(vm: AppViewModel, chain: String, name: String, kcal: Int, left: Double, fits: Boolean, showChain: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text((if (showChain) "$chain · " else "") + "$kcal kcal" + if (fits) " · ${f0(left - kcal)} left after" else " · ${f0(kcal - left)} over",
                style = MaterialTheme.typography.bodySmall, color = if (fits) Muted else OneUi.Orange)
        }
        uk.matty77o.leanline.ui.SoftPillButton(onClick = {
            vm.logChainItem("$name · $chain", kcal)
        }) { Text("Log") }
    }
}
