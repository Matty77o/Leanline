package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage

@Composable
fun AssistantScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val prompts = listOf(
        "Calories today" to "How many calories have I eaten today?",
        "My calorie deficit" to "What is my estimated calorie deficit?",
        "Weight changes" to "Why has my weight gone up?",
        "Target date" to "When might I reach my target?",
        "Protein" to "How much protein have I had today?",
        "Weekly progress" to "How am I doing this week?"
    )
    fun ask(text: String) {
        if (text.isBlank() || loading) return
        question = text
        loading = true
        answer = null
        scope.launch {
            answer = runCatching { vm.assistantReply(text) }
                .getOrElse { "I couldn't analyse that just now: ${it.message ?: "unknown error"}" }
            loading = false
        }
    }

    SubPage("Leanline assistant", { nav.pop() }, "Your weight-loss data, analysed privately on this device") {
        item {
            AppCard(padding = 18.dp) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = OneUi.Blue.copy(alpha = 0.14f)) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = OneUi.Blue, modifier = Modifier.padding(10.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Ask about your progress", style = MaterialTheme.typography.titleMedium)
                        Text("Food, weight, activity and your trends.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    label = { Text("What would you like to know?") },
                    placeholder = { Text("e.g. Why has my weight changed?") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp)
                )
                Button(
                    onClick = { ask(question) },
                    enabled = question.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                ) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    else Icon(Icons.Rounded.Send, null, modifier = Modifier.padding(end = 8.dp))
                    Text(if (loading) "Looking at your data…" else "Ask Leanline")
                }
            }
        }
        item {
            AppCard(padding = 18.dp) {
                Text("Quick questions", style = MaterialTheme.typography.titleMedium)
                Text("Tap one to get an instant summary.", style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                prompts.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (label, prompt) ->
                            Surface(
                                modifier = Modifier.weight(1f).padding(vertical = 4.dp).clickable { ask(prompt) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        answer?.let { result ->
            item {
                AppCard(padding = 18.dp) {
                    Text("Your answer", style = MaterialTheme.typography.titleMedium)
                    Text(result, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
                    TextButton(onClick = { answer = null }, modifier = Modifier.padding(top = 4.dp)) { Text("Clear answer") }
                }
            }
        }
        item {
            Note("Leanline uses your saved entries and its own estimates. It keeps measured facts, estimates and predictions separate. It does not diagnose conditions or send your personal records to an AI service.")
        }
    }
}
