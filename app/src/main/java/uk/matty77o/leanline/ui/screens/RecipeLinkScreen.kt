package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage

@Composable
fun RecipeLinkScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var url by remember { mutableStateOf(clip.getText()?.text?.takeIf { it.startsWith("http") }.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var shareId by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<AppViewModel.LinkImport?>(null) }
    SubPage("Recipe from a link", { nav.pop() }, "BBC Good Food, Jamie Oliver, Tesco Real Food and most recipe sites", look = uk.matty77o.leanline.ui.Tools.RecipeLink) {
        item {
            AppCard {
                CardTitle("Paste the recipe's link")
                androidx.compose.material3.TextField(url, { url = it.trim(); error = null }, label = { Text("https://…") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(), colors = uk.matty77o.leanline.ui.filledFieldColors())
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    busy = true; error = null; result = null
                    scope.launch {
                        runCatching { vm.importRecipe(url) }.onSuccess { result = it }.onFailure { error = it.message ?: "Couldn't read that recipe." }
                        busy = false
                    }
                }, enabled = url.startsWith("http") && !busy, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text(if (busy) "Reading the recipe…" else "Work out the nutrition")
                }
                error?.let { Text(it, color = OneUi.Red, modifier = Modifier.padding(top = 8.dp)) }
                Note("Ingredients are matched to UK food data (CoFID). Things like \"2 onions\" use typical weights and are marked as estimates, so check them in the recipe.")
            }
        }
        result?.let { r ->
            item {
                AppCard {
                    CardTitle(r.name)
                    Text("Serves ${r.portions} · matched ${r.matched.size} of ${r.matched.size + r.unmatched.size} ingredients", color = Muted)
                    r.matched.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                    if (r.unmatched.isNotEmpty()) {
                        Text("Couldn't match (add these yourself if they matter):", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
                        r.unmatched.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Muted) }
                    }
                    uk.matty77o.leanline.ui.PillButton(onClick = { nav.replace(Route.RecipeEditor(r.recipeId)) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Check and edit the recipe")
                    }
                    // Optional: share it to LemyPoints (only healthy ones, 8 LP a portion or under, can go on).
                    if (uk.matty77o.leanline.net.LemyPointsCloud.available(androidx.compose.ui.platform.LocalContext.current))
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { shareId = r.recipeId }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text("Share to LemyPoints") }
                }
            }
        }
    }
    shareId?.let { id -> ShareDialog(vm, id) { msg -> shareId = null; msg?.let { vm.message.value = it } } }
}
