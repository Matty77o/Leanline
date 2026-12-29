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
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    var stage by remember { mutableStateOf<uk.matty77o.leanline.lemy.LemyStage?>(null) }
    val prompts = listOf(
        "Calories today" to "How many calories have I eaten today?",
        "Protein today" to "How much protein have I had today?",
        "Calorie balance" to "What is my estimated calorie deficit?",
        "Weight change" to "Why has my weight gone up?",
        "Weekly check-in" to WEEKLY,
        "Weekly summary" to "How am I doing this week?",
        "Target date" to "When might I reach my target?",
        "Average steps" to "What were my average steps this week?",
        "Average sleep" to "How much sleep did I average this week?",
        "Exercise this week" to "How much exercise did I log this week?",
        "Water this week" to "How much water did I drink this week?"
    )

    fun ask(text: String) {
        if (text.isBlank() || loading) return
        question = if (text == WEEKLY) "How did last week go?" else text
        loading = true
        answer = null
        scope.launch {
            val line = runCatching {
                if (text == WEEKLY) vm.weeklyCheckIn() ?: uk.matty77o.leanline.lemy.Line("Not enough data yet for a check-in. Log a week and ask me again.", uk.matty77o.leanline.lemy.Mood.SLEEPY)
                else {
                    val reply = vm.assistantReply(text)
                    val refused = uk.matty77o.leanline.engine.AssistantSafety.refusal(text) != null
                    uk.matty77o.leanline.lemy.Line(reply, if (refused) uk.matty77o.leanline.lemy.Mood.WORRIED else uk.matty77o.leanline.lemy.Mood.HAPPY)
                }
            }.getOrElse { uk.matty77o.leanline.lemy.Line("I couldn't work that out just now: ${it.message ?: "unknown error"}", uk.matty77o.leanline.lemy.Mood.SAD) }
            answer = line.text
            stage?.say(line)
            loading = false
        }
    }

    SubPage("Ask ${uk.matty77o.leanline.lemy.LemyName.value}", { nav.pop() }, "Your weight-loss data, explained privately on this device") {
        item {
            LemyCave({ stage = it }, Modifier.height(230.dp),
                uk.matty77o.leanline.lemy.Line("Go on then, ask me anything about your food, weight or week.", uk.matty77o.leanline.lemy.Mood.HAPPY))
        }
        item {
            AppCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(16.dp), color = OneUi.Blue.copy(alpha = 0.14f)) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = OneUi.Blue, modifier = Modifier.padding(12.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Understand your progress", style = MaterialTheme.typography.titleMedium)
                        Text("Ask about food, activity, weight trends and your estimates.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                androidx.compose.material3.TextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    label = { Text("Your question") },
                    placeholder = { Text("e.g. Why has my weight changed?") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                uk.matty77o.leanline.ui.PillButton(
                    onClick = { ask(question) },
                    enabled = question.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                ) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    else Icon(Icons.Rounded.Send, null, modifier = Modifier.padding(end = 8.dp))
                    Text(if (loading) "${uk.matty77o.leanline.lemy.LemyName.value} is thinking…" else "Ask ${uk.matty77o.leanline.lemy.LemyName.value}")
                }
            }
        }
        item {
            AppCard(padding = 18.dp) {
                Text("Quick questions", style = MaterialTheme.typography.titleMedium)
                Text("Choose a question to get a quick answer from your records.", color = Muted,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
                prompts.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (label, prompt) ->
                            Surface(
                                modifier = Modifier.weight(1f).padding(bottom = 8.dp).clickable { ask(prompt) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                            ) {
                                Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        answer?.let { result ->
            item {
                AppCard(padding = 18.dp) {
                    Text("Your answer", style = MaterialTheme.typography.titleMedium)
                    Text(result, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { answer = null }, modifier = Modifier.padding(top = 4.dp)) { Text("Clear answer") }
                }
            }
        }
        item {
            Note("Answers use the entries saved in Lemy. Recorded measurements, estimates and predictions are kept distinct. Your personal records are not sent to an AI service, and the assistant does not diagnose medical conditions.")
        }
    }
}

private const val WEEKLY = "__weekly_check_in__"
