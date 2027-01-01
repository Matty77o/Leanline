package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.RecipeName
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.GroupCard
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.RowDivider
import uk.matty77o.leanline.ui.SubPage

/** All your recipes in one scrolling list: tap one to open it, or the bin to delete it. */
@Composable
fun YourRecipesScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val recipes by vm.recipeList.collectAsState()
    var deleting by remember { mutableStateOf<RecipeName?>(null) }
    SubPage("Your recipes", { nav.pop() }, if (recipes.isEmpty()) "None yet" else "${recipes.size} recipe${if (recipes.size == 1) "" else "s"}") {
        if (recipes.isEmpty()) item {
            AppCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("No recipes yet. Add food, then tap Create a recipe or meal.", style = MaterialTheme.typography.bodyLarge, color = Muted)
            }
        } else item {
            GroupCard {
                recipes.forEachIndexed { i, r -> androidx.compose.runtime.key(r.id) {
                    // A whole recipe can't come back, so swiping asks first.
                    uk.matty77o.leanline.ui.SwipeRow(removeLabel = "Delete", onRemove = { deleting = r }, onEdit = { nav.push(Route.RecipeEditor(r.id)) }, confirmFirst = true) {
                    Row(Modifier.fillMaxWidth().clickable { nav.push(Route.RecipeEditor(r.id)) }.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.bodyLarge)
                            Row(Modifier.padding(top = 4.dp)) { uk.matty77o.leanline.ui.PersonTag(vm.ownerOf(r)) }
                        }
                    }
                    }
                    if (i < recipes.size - 1) RowDivider(20.dp)
                } }
            }
        }
        item { Note("Deleting a recipe doesn't change your diary: anything you've already logged from it stays. With household sync on, it's deleted on the other phone too.",
            Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
    deleting?.let { r ->
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { deleting = null }, title = { Text("Delete ${r.name}?") },
            text = { Text("The recipe and its ingredients are removed. Anything you've already logged from it stays in your diary.") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deleteRecipe(r.id); deleting = null }) { Text("Delete") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { deleting = null }) { Text("Cancel") } })
    }
}
