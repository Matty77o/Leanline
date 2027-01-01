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
                uk.matty77o.leanline.ui.PillButton(onClick = { making = true }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) { Text(if (p == null) "Plan next week" else "Make a new plan") }
                if (p != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scope.launch {
                        val f = withContext(Dispatchers.IO) { vm.weekPlanPdf(p) }
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                            .putExtra(Intent.EXTRA_SUBJECT, f.nameWithoutExtension).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share the meal plan"))
                    } }, modifier = Modifier.weight(1f)) { Text("Share PDF") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nav.push(Route.Shopping) }, modifier = Modifier.weight(1f)) { Text("Shopping list") }
                }
            }
        }
        if (p == null && busy == null) item {
            AppCard { Text("No plan yet. Pick your cuisines and Lemy fills in the week, using what you've already got first, then puts what you need on the shopping list.",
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
                            Text(if (p.split || d.portions.isNotEmpty()) p.people.joinToString(" · ") { "$it ${f0(p.kcalFor(d, it))}" } else "${f0(p.kcalFor(d, null))} kcal",
                                style = MaterialTheme.typography.labelLarge, color = Muted)
                        }
                        if (d.portions.any { it.value != 1.0 }) Text("Portions: " + d.portions.entries.joinToString(" · ") { "${it.key} ${uk.matty77o.leanline.data.WeekPlanner.portionText(it.value)}" },
                            style = MaterialTheme.typography.bodySmall, color = OneUi.Blue)
                        MEAL_ROWS.forEach { (k, emoji, label0) -> d.meals[k].orEmpty().forEach { sv -> val r = sv.recipe; val label = if (sv.person != null) "$label0 · ${sv.person}" else label0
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
    var split by remember { mutableStateOf(prefs.getBoolean("split_lunch", true)) }
    val hasWorker = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) }
    var kit by remember { mutableStateOf(uk.matty77o.leanline.data.KitchenStore.load(ctx)) }
    var custom by remember { mutableStateOf(prefs.getString("custom_cuisines", "").orEmpty().split('|').filter { it.isNotBlank() }) }
    var newCuisine by remember { mutableStateOf("") }
    var kitOpen by remember { mutableStateOf(kit.isEmpty) }
    val owners by androidx.compose.runtime.produceState(emptyList<String>()) { value = vm.recipeOwners() }
    // name, dislikes, calories a day (blank = normal portions)
    val people = remember { androidx.compose.runtime.mutableStateListOf<Triple<String, String, String>>() }
    LaunchedEffect(owners) {
        if (people.isEmpty()) {
            val me = uk.matty77o.leanline.sync.HouseholdSync.myName(ctx)
            val myKcal = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE).getFloat("kcal_target", 0f).toInt()
            people.addAll(uk.matty77o.leanline.data.PlanPeople.load(ctx, listOf(me) + owners).map {
                Triple(it.name, it.dislikes.joinToString(", "), (it.kcal ?: if (it.name == me && myKcal > 0) myKcal else null)?.toString().orEmpty()) })
        }
    }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose, title = { Text("Plan next week") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Who's eating, and what don't they like?", style = MaterialTheme.typography.labelLarge)
            people.forEachIndexed { i, (name, dis, kcal) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    androidx.compose.material3.TextField(name, { people[i] = Triple(it, dis, kcal) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                        // Remove sits inside the name box as a small ✕, not a separate button.
                        trailingIcon = if (people.size > 1) ({ androidx.compose.material3.IconButton(onClick = { people.removeAt(i) }) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, "Remove ${name.ifBlank { "this person" }}") } }) else null)
                }
                androidx.compose.material3.TextField(dis, { people[i] = Triple(name, it, kcal) }, label = { Text("${name.ifBlank { "They" }} doesn't like…") },
                    placeholder = { Text("e.g. fish, mushrooms, olives") }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                androidx.compose.material3.TextField(kcal, { v -> people[i] = Triple(name, dis, v.filter { it.isDigit() }.take(4)) },
                    label = { Text("Calories a day (optional)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            }
            Text("Groups work too: fish, seafood, meat, red meat, pork, dairy, cheese, nuts, gluten, spicy, vegetarian, vegan.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { people.add(Triple("", "", "")) }) { Text("+ Add someone") }
            if (people.size > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Separate lunches", style = MaterialTheme.typography.bodyLarge)
                    Text("Each person gets their own lunch, e.g. a ham sandwich for one and yoghurt and fruit for the other.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Switch(split, { split = it })
            }
            KitchenEditor(kit, kitOpen, { kitOpen = it }) { kit = it }
            Text("Cuisines", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (WorldRecipes.CUISINES + custom).forEach { c -> FilterChip(c in chosen, { chosen = if (c in chosen) chosen - c else chosen + c }, label = { Text(c) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.TextField(newCuisine, { newCuisine = it.take(30) }, label = { Text("Type another cuisine") },
                    placeholder = { Text("e.g. Greek, Kurdish, Thai") }, singleLine = true, modifier = Modifier.weight(1f), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.SoftPillButton(enabled = newCuisine.isNotBlank(), onClick = {
                    val c = newCuisine.trim().replaceFirstChar { it.uppercase() }
                    if (c !in custom && c !in WorldRecipes.CUISINES) custom = custom + c
                    chosen = chosen + c; newCuisine = ""
                }) { Text("Add") }
            }
            if (custom.any { it in chosen } && !(ai && hasWorker)) Text("Lemy's own recipes don't cover ${custom.filter { it in chosen }.joinToString(", ")} yet; turn on Fresh ideas with AI below for those.",
                style = MaterialTheme.typography.bodySmall, color = Muted)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Fresh ideas with AI", style = MaterialTheme.typography.bodyLarge)
                    Text(if (hasWorker) "New recipes each week from your own Worker. It's sent the cuisines, what you've got and the dislikes above, nothing about your health."
                        else "Turn on AI in Me → AI photos and ideas to use this.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Switch(ai && hasWorker, { ai = it }, enabled = hasWorker)
            }
            Text("Nothing repeats in the week.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
        } },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = chosen.isNotEmpty(), onClick = {
            val list = people.filter { it.first.isNotBlank() }.map { uk.matty77o.leanline.data.PlanPeople.Person(it.first.trim(),
                uk.matty77o.leanline.data.PlanPeople.parse(it.second), it.third.toIntOrNull()?.takeIf { k -> k in 800..6000 }) }
            uk.matty77o.leanline.data.PlanPeople.save(ctx, list)
            uk.matty77o.leanline.data.KitchenStore.save(ctx, kit)
            prefs.edit().putStringSet("cuisines", chosen).putBoolean("ai", ai).putBoolean("split_lunch", split).putString("custom_cuisines", custom.joinToString("|")).apply()
            vm.planWeek(chosen, ai && hasWorker, list, split); onClose()
        }) { Text("Plan it") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Cancel") } })
}

@Composable
fun RecipeDialog(vm: AppViewModel, r: WorldRecipes.Recipe, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = r.perPortion
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose, title = { Text(r.name) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("${r.cuisine} · ${r.minutes} min · serves ${r.portions}" + if (r.ai) " · AI idea" else "", style = MaterialTheme.typography.bodySmall, color = Muted)
            Text("Per portion: ${f0(p.kcal)} kcal · ${f0(p.protein)} g protein · ${f0(p.carbs)} g carbs · ${f0(p.sugars)} g sugars · ${f0(p.fat)} g fat",
                style = MaterialTheme.typography.bodySmall, color = OneUi.Blue, modifier = Modifier.padding(top = 4.dp))
            CardTitle("Ingredients")
            r.ingredients.forEach { Text("• ${it.shop} · ${f0(it.grams)} g", style = MaterialTheme.typography.bodyMedium) }
            if (r.extras.isNotEmpty()) Text("Plus: " + r.extras.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
            CardTitle("Method")
            val kit = remember { uk.matty77o.leanline.data.KitchenStore.load(ctx) }
            r.steps.forEachIndexed { i, s -> Text("${i + 1}. ${uk.matty77o.leanline.engine.Kitchen.adapt(s, kit)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
        } },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { vm.cookWorldRecipe(r); onClose() }) { Text("Save to my recipes") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Close") } })
}

/** What cooking equipment the household has, so recipes are written for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitchenEditor(kit: uk.matty77o.leanline.engine.Kitchen.Kit, open: Boolean, onOpen: (Boolean) -> Unit, onChange: (uk.matty77o.leanline.engine.Kitchen.Kit) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onOpen(!open) }.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Your kitchen", style = MaterialTheme.typography.labelLarge)
            Text(if (kit.isEmpty) "Tell us what you cook with, so recipes use it" else kit.describe(), style = MaterialTheme.typography.bodySmall, color = Muted,
                maxLines = if (open) 4 else 2, overflow = TextOverflow.Ellipsis)
        }
        Text(if (open) "Done" else "Change", style = MaterialTheme.typography.labelLarge, color = OneUi.Blue)
    }
    if (!open) return
    Text("Oven", style = MaterialTheme.typography.bodySmall, color = Muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(uk.matty77o.leanline.engine.Kitchen.Oven.FAN to "Fan", uk.matty77o.leanline.engine.Kitchen.Oven.CONVENTIONAL to "Conventional", uk.matty77o.leanline.engine.Kitchen.Oven.GAS to "Gas", null to "None").forEach { (o, l) ->
            FilterChip(kit.oven == o, { onChange(kit.copy(oven = o)) }, label = { Text(l) }) }
    }
    Text("Hob", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(uk.matty77o.leanline.engine.Kitchen.Hob.INDUCTION to "Induction", uk.matty77o.leanline.engine.Kitchen.Hob.ELECTRIC to "Electric", uk.matty77o.leanline.engine.Kitchen.Hob.GAS to "Gas", null to "None").forEach { (h, l) ->
            FilterChip(kit.hob == h, { onChange(kit.copy(hob = h)) }, label = { Text(l) }) }
    }
    if (kit.hasLevels) {
        var max by remember { mutableStateOf(kit.hobMax.toString()) }
        androidx.compose.material3.TextField(max, { v -> max = v.filter { it.isDigit() }.take(2); max.toIntOrNull()?.takeIf { it in 3..20 }?.let { onChange(kit.copy(hobMax = it)) } },
            label = { Text("Hob's highest number") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
    }
    Text("Also", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(kit.ninja, { onChange(kit.copy(ninja = !kit.ninja)) }, label = { Text("Ninja Combi") })
        FilterChip(kit.airFryer, { onChange(kit.copy(airFryer = !kit.airFryer)) }, label = { Text("Air fryer") })
        FilterChip(kit.microwave, { onChange(kit.copy(microwave = !kit.microwave)) }, label = { Text("Microwave") })
        FilterChip(kit.kettle, { onChange(kit.copy(kettle = !kit.kettle)) }, label = { Text("Kettle") })
        FilterChip(kit.grill, { onChange(kit.copy(grill = !kit.grill)) }, label = { Text("Grill") })
        FilterChip(kit.toaster, { onChange(kit.copy(toaster = !kit.toaster)) }, label = { Text("Toaster") })
        FilterChip(kit.toastieMaker, { onChange(kit.copy(toastieMaker = !kit.toastieMaker)) }, label = { Text("Toastie maker") })
        FilterChip(kit.slowCooker, { onChange(kit.copy(slowCooker = !kit.slowCooker)) }, label = { Text("Slow cooker") })
    }
    var typed by remember { mutableStateOf(kit.other.joinToString(", ")) }
    androidx.compose.material3.TextField(typed, { v -> typed = v; onChange(kit.copy(other = v.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() })) },
        label = { Text("Anything else? Type it in") }, placeholder = { Text("e.g. rice cooker, blender, George Foreman grill") },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
}
