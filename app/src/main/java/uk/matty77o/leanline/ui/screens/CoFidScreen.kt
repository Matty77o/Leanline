package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.CoFidDatabase
import uk.matty77o.leanline.data.CoFidFood
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.CoFidNutrientLabels
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1

@Composable
fun CoFidScreen(vm: AppViewModel, meal: Meal, day: Long) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CoFidFood>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun search() {
        if (query.trim().length < 2) return
        loading = true; error = null
        scope.launch {
            try { results = CoFidDatabase.search(ctx, query); if (results.isEmpty()) error = "No matching CoFID foods. Try a shorter or alternative description." }
            catch (e: Exception) { error = "The offline CoFID dataset isn't available in this build yet: ${e.message}" }
            loading = false
        }
    }
    SubPage("UK food composition", { nav.pop() }, "Official CoFID 2021 · offline generic foods", look = uk.matty77o.leanline.ui.Tools.UkFoods) {
        item {
            AppCard {
                androidx.compose.material3.TextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search UK foods") },
                    leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Search, null) }, singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.PillButton(onClick = { search() }, enabled = query.trim().length >= 2 && !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    if (loading) CircularProgressIndicator()
                    else Text("Search CoFID")
                }
            }
        }
        item { Note("CoFID contains typical analytical values for generic foods, not current branded product labels. Values are per 100 g. A source value marked 'trace' is displayed as trace rather than misleadingly as zero; fibre not reported by CoFID remains unknown. For packaged products, use the exact UK pack or manufacturer information.") }
        if (error != null) item { Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
        items(results) { food ->
            AppCard(modifier = Modifier.clickable {
                scope.launch {
                    val id = vm.saveFoodNow(food.toFood())
                    nav.push(Route.Portion(food.toFood().copy(id = id), meal, day))
                }
            }) {
                Text(food.name, style = MaterialTheme.typography.titleMedium)
                Text("CoFID code ${food.code}", color = Muted, style = MaterialTheme.typography.labelSmall)
                Text("Per 100 g · ${f0(food.kcal)} kcal · Protein ${food.nutrientLabel("protein", food.protein)} g · Carbs ${food.nutrientLabel("carbs", food.carbs)} g · Fat ${food.nutrientLabel("fat", food.fat)} g", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                val fibreLabel = when {
                    food.fibre == null -> "not reported"
                    food.nutrientIsTrace("fibre") -> "trace"
                    else -> f1(food.fibre)
                }
                Text("Saturates ${food.nutrientLabel("satFat", food.satFat)} g · Sugars ${food.nutrientLabel("sugars", food.sugars)} g · Fibre $fibreLabel g · Salt ${food.nutrientLabel("salt", food.salt)} g", style = MaterialTheme.typography.bodySmall, color = Muted)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("${f0(food.kcal)} kcal", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("P ${f1(food.protein)} g  C ${f1(food.carbs)} g  F ${f1(food.fat)} g", style = MaterialTheme.typography.bodySmall)
                }
                Text("Per 100 g · tap to add", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        item { Note(CoFidDatabase.ATTRIBUTION) }
    }
}

private fun CoFidFood.nutrientIsTrace(nutrient: String): Boolean =
    CoFidNutrientLabels.isTrace(nutrient, traceValues)

private fun CoFidFood.nutrientLabel(nutrient: String, value: Double): String =
    if (nutrientIsTrace(nutrient)) "trace" else f1(value)
