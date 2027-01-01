package uk.matty77o.leanline.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.WorldRecipes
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

/** Recipe ideas from around the world, best first for what's in your cupboards, and next week's dinners in one tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldRecipesScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("world_recipes", Context.MODE_PRIVATE) }
    var chosen by remember { mutableStateOf(prefs.getStringSet("cuisines", null) ?: WorldRecipes.CUISINES.toSet()) }
    val pantry by vm.pantry.collectAsState()
    val all by produceState(emptyList<WorldRecipes.Recipe>()) { value = vm.worldRecipes() }
    var open by remember { mutableStateOf<String?>(null) }
    var meal by remember { mutableStateOf("dinner") }
    val people = remember { uk.matty77o.leanline.data.PlanPeople.load(ctx, emptyList()) }
    val kit = remember { uk.matty77o.leanline.data.KitchenStore.load(ctx) }
    val forMeal = all.filter { meal in it.meals && (meal == "snack" || it.cuisine in chosen) }
    val shown = forMeal.filter { r -> people.none { uk.matty77o.leanline.data.PlanPeople.dislikes(r, it.dislikes) } && uk.matty77o.leanline.engine.Kitchen.missing(r.steps, kit).isEmpty() }
        .sortedByDescending { vm.haveOf(it, pantry).toDouble() / it.ingredients.size }
    val hidden = forMeal.size - shown.size

    SubPage("Recipe ideas", { nav.pop() }, "From around the world, best first for what you've got", look = uk.matty77o.leanline.ui.Tools.RecipeIdeas) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorldRecipes.CUISINES.forEach { c ->
                        FilterChip(c in chosen, { chosen = if (c in chosen) chosen - c else chosen + c; prefs.edit().putStringSet("cuisines", chosen).apply() },
                            label = { Text(c) })
                    }
                }
                uk.matty77o.leanline.ui.PillRow(listOf("Breakfast", "Lunch", "Dinner", "Snacks"), WorldRecipes.MEALS.indexOf(meal)) { meal = WorldRecipes.MEALS[it] }
                uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.WeekPlan) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Plan the whole week")
                }
            }
        }
        if (hidden > 0) item { Note("Hiding $hidden with something ${if (people.size > 1) "someone doesn't" else "you don't"} like. Change that in Week's meals → Make a new plan.",
            Modifier.padding(horizontal = 24.dp)) }
        shown.forEach { r ->
            item(key = r.name) {
                val have = vm.haveOf(r, pantry)
                val p = r.perPortion
                AppCard(onClick = { open = if (open == r.name) null else r.name }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("${r.cuisine} · ${r.minutes} min · serves ${r.portions}" + (if (r.ai) " · AI idea" else ""), style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${f0(p.kcal)} kcal", style = MaterialTheme.typography.titleMedium)
                            Text("${f0(p.protein)} g protein", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                    Text("You've got $have of ${r.ingredients.size}", color = if (have * 2 >= r.ingredients.size) OneUi.Green else Muted,
                        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    if (open == r.name) {
                        CardTitle("Ingredients")
                        r.ingredients.forEach { i ->
                            val got = uk.matty77o.leanline.engine.PantryStock.have(pantry,
                                { x -> uk.matty77o.leanline.engine.PantryStock.Item(x.name, x.brand, x.barcode, x.portionG, x.packG, x.count, x.gramsLeft) }, i.shop) != null
                            Text((if (got) "✅ " else "• ") + "${i.shop} · ${f0(i.grams)} g", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (r.extras.isNotEmpty()) Text("Plus: " + r.extras.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
                        CardTitle("Method")
                        r.steps.forEachIndexed { n, s -> Text("${n + 1}. ${uk.matty77o.leanline.engine.Kitchen.adapt(s, kit)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                        uk.matty77o.leanline.ui.MoreText("Per portion: ${f0(p.kcal)} kcal · ${f0(p.protein)} g protein · ${f0(p.carbs)} g carbs · ${f0(p.sugars)} g sugars · ${f0(p.fat)} g fat", modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            uk.matty77o.leanline.ui.PillButton(onClick = { vm.cookWorldRecipe(r) }, modifier = Modifier.weight(1f)) { Text("Save to my recipes") }
                            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scope.launch { val id = vm.saveWorldRecipe(r); vm.addRecipeToShopping(id, r.name, 1) } },
                                modifier = Modifier.weight(1f)) { Text("Shopping list") }
                        }
                    }
                }
            }
        }
        item { Note("Lemy's own simple recipes. Nutrition is worked out from UK food data (CoFID 2021) for each ingredient; herbs, spices and stock aren't counted.",
            Modifier.padding(horizontal = 24.dp)) }
    }
}
