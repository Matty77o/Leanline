package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.WeekPlanStore
import uk.matty77o.leanline.data.WorldRecipes
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MEAL_ROWS = listOf(Triple("breakfast", "🍳", "Breakfast"), Triple("lunch", "🥪", "Lunch"), Triple("dinner", "🍲", "Dinner"), Triple("snack", "🍎", "Snack"))

/** The week's meals at a glance: four meals a day, tap one for the recipe. Share as a PDF. */
@Composable
fun WeekPlanScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.loadWeekPlan() }
    val plan by vm.weekPlan.collectAsState()
    val busy by vm.weekPlanBusy.collectAsState()
    var making by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<WorldRecipes.Recipe?>(null) }
    val p = plan

    SubPage("Week's meals", { nav.pop() }, p?.let { "Week of " + LocalDate.ofEpochDay(it.monday).format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK)) }
        ?: "Breakfast, lunch, dinner and a snack each day") {
        busy?.let { b -> item {
            AppCard { Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp); Spacer(Modifier.width(14.dp))
                Text(b, style = MaterialTheme.typography.bodyLarge)
            } }
        } }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Button(onClick = { making = true }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) { Text(if (p == null) "Plan next week" else "Make a new plan") }
                if (p != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch {
                        val f = withContext(Dispatchers.IO) { vm.weekPlanPdf(p) }
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                            .putExtra(Intent.EXTRA_SUBJECT, f.nameWithoutExtension).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share the meal plan"))
                    } }, modifier = Modifier.weight(1f)) { Text("Share PDF") }
                    OutlinedButton(onClick = { nav.push(Route.Shopping) }, modifier = Modifier.weight(1f)) { Text("Shopping list") }
                }
            }
        }
        if (p == null && busy == null) item {
            AppCard { Text("No plan yet. Pick your cuisines and Leanline fills in the week, using what you've already got first, then puts what you need on the shopping list.",
                style = MaterialTheme.typography.bodyLarge, color = Muted) }
        }
        if (p != null) {
            if (p.note.isNotBlank()) item { Note(p.note, Modifier.padding(horizontal = 24.dp)) }
            p.days.forEach { d ->
                item(key = d.epochDay) {
                    val date = LocalDate.ofEpochDay(d.epochDay)
                    AppCard(padding = 18.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(date.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK)), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("${f0(d.meals.values.sumOf { it.perPortion.kcal })} kcal", style = MaterialTheme.typography.labelLarge, color = Muted)
                        }
                        MEAL_ROWS.forEach { (k, emoji, label) -> d.meals[k]?.let { r ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { open = r }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(emoji, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
                                    Text(r.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("${f0(r.perPortion.kcal)}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                            }
                        } }
                    }
                }
            }
            item { Note("Calories are for one portion, worked out from UK food data (CoFID 2021). Tap a meal for the recipe." +
                if (p.usedAi) " Meals marked AI idea were written by your AI; their nutrition still comes from UK food data." else "", Modifier.padding(horizontal = 24.dp)) }
        }
    }
    if (making) MakePlanDialog(vm) { making = false }
    open?.let { r -> RecipeDialog(vm, r) { open = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MakePlanDialog(vm: AppViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("world_recipes", Context.MODE_PRIVATE) }
    var chosen by remember { mutableStateOf(prefs.getStringSet("cuisines", null) ?: WorldRecipes.CUISINES.toSet()) }
    var ai by remember { mutableStateOf(prefs.getBoolean("ai", false)) }
    val hasWorker = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Plan next week") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Cuisines", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WorldRecipes.CUISINES.forEach { c -> FilterChip(c in chosen, { chosen = if (c in chosen) chosen - c else chosen + c }, label = { Text(c) }) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Fresh ideas with AI", style = MaterialTheme.typography.bodyLarge)
                    Text(if (hasWorker) "New recipes each week from your own Worker. It's sent the cuisines and the names of what you've got, nothing about your health."
                        else "Add your Worker in Connections to use this.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Switch(ai && hasWorker, { ai = it }, enabled = hasWorker)
            }
        } },
        confirmButton = { TextButton(enabled = chosen.isNotEmpty(), onClick = {
            prefs.edit().putStringSet("cuisines", chosen).putBoolean("ai", ai).apply()
            vm.planWeek(chosen, ai && hasWorker); onClose()
        }) { Text("Plan it") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
fun RecipeDialog(vm: AppViewModel, r: WorldRecipes.Recipe, onClose: () -> Unit) {
    val p = r.perPortion
    AlertDialog(onDismissRequest = onClose, title = { Text(r.name) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("${r.cuisine} · ${r.minutes} min · serves ${r.portions}" + if (r.ai) " · AI idea" else "", style = MaterialTheme.typography.bodySmall, color = Muted)
            Text("Per portion: ${f0(p.kcal)} kcal · ${f0(p.protein)} g protein · ${f0(p.carbs)} g carbs · ${f0(p.sugars)} g sugars · ${f0(p.fat)} g fat",
                style = MaterialTheme.typography.bodySmall, color = OneUi.Blue, modifier = Modifier.padding(top = 4.dp))
            CardTitle("Ingredients")
            r.ingredients.forEach { Text("• ${it.shop} · ${f0(it.grams)} g", style = MaterialTheme.typography.bodyMedium) }
            if (r.extras.isNotEmpty()) Text("Plus: " + r.extras.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
            CardTitle("Method")
            r.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
        } },
        confirmButton = { TextButton(onClick = { vm.cookWorldRecipe(r); onClose() }) { Text("Save to my recipes") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
}
