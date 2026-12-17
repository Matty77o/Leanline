package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import uk.matty77o.leanline.ui.SubPage

@Composable
fun AssistantScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val prompts = listOf(
        "How many calories have I eaten today?",
        "How much protein have I had today?",
        "What is my estimated calorie deficit?",
        "Why has my weight gone up?",
        "How am I doing this week?",
        "When might I reach my target?"
    )
    fun ask(text: String) {
        if (text.isBlank() || loading) return
        question = text
        loading = true
        answer = null
        scope.launch {
            answer = runCatching { vm.assistantReply(text) }.getOrElse { "I couldn't analyse that just now: ${it.message ?: "unknown error"}" }
            loading = false
        }
    }
    SubPage("Weight-loss assistant", { nav.pop() }, "Your own Leanline data · processed on this device") {
        item {
            AppCard {
                Text("Ask about your progress", style = MaterialTheme.typography.titleLarge)
                Text("I use your logged food, weigh-ins, activity, hydration and toilet records, alongside Leanline's estimates.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Ask a weight-loss question") },
                    minLines = 2,
                    maxLines = 4
                )
                Button(onClick = { ask(question) }, enabled = question.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    Text(if (loading) "Analysing…" else "Ask Leanline")
                }
            }
        }
        item {
            AppCard {
                Text("Suggested questions", style = MaterialTheme.typography.titleLarge)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    prompts.forEach { prompt ->
                        TextButton(onClick = { ask(prompt) }, modifier = Modifier.fillMaxWidth()) {
                            Text(prompt, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        answer?.let { result ->
            item {
                AppCard {
                    Text("Answer", style = MaterialTheme.typography.titleLarge)
                    Text(result, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        item {
            Note("Measured entries, estimates and predictions are kept distinct. The assistant does not diagnose conditions or send your personal records to an AI service.")
        }
    }
}
