package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.engine.Seasons
import uk.matty77o.leanline.motivate.LemySounds
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.LocalLookVersion
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.SeasonTheme

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(on, set)
    }
}

/** Plus: seasonal colours for the app. */
@Composable
fun SeasonThemeCard() {
    val ctx = LocalContext.current
    val version = LocalLookVersion.current
    var on by remember { mutableStateOf(SeasonTheme.on(ctx)) }
    val now = remember { Seasons.now() }
    AppCard {
        Text("🎄 Seasonal themes", style = MaterialTheme.typography.titleMedium)
        Text("Lemy's colours change for the feast days you celebrate: red and green at Christmas, teal and gold for Eid, purple and orange for Diwali and more. Lemy dresses head to toe for each one too.",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        SwitchRow("Seasonal colours", now?.let { "Now: ${it.emoji} ${it.name}" } ?: "Nothing on right now", on) { on = it; SeasonTheme.set(ctx, it); version.intValue++ }
        Note("Follows the feast days you've chosen in Me → Feast days. Holiday outfits can be switched off in Lemy's wardrobe.")
    }
}

/** Plus: Lemy's notification sound and voice. */
@Composable
fun LemySoundCard() {
    val ctx = LocalContext.current
    var sound by remember { mutableStateOf(LemySounds.sound(ctx)) }
    var reminders by remember { mutableStateOf(LemySounds.voiceReminders(ctx)) }
    var inApp by remember { mutableStateOf(LemySounds.voiceInApp(ctx)) }
    AppCard {
        Text("🔔 Lemy's sound and voice", style = MaterialTheme.typography.titleMedium)
        Text("The sound for Lemy's reminders: mood check-ins, tips, nudges, sleep and pep talks. Tap one to hear it.", style = MaterialTheme.typography.bodySmall, color = Muted)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            items(LemySounds.Sound.entries) { s ->
                FilterChip(selected = sound == s, onClick = { sound = s; LemySounds.setSound(ctx, s); LemySounds.preview(ctx, s) }, label = { Text(s.label) })
            }
        }
        SwitchRow("Say reminders out loud", "Lemy reads his reminders aloud. Never on silent or vibrate, or during a call.", reminders) { reminders = it; LemySounds.setVoiceReminders(ctx, it) }
        SwitchRow("Talk in the app", "Lemy says his speech bubbles out loud.", inApp) {
            inApp = it; LemySounds.setVoiceInApp(ctx, it)
            if (it) uk.matty77o.leanline.motivate.LemyVoice.say(ctx, "Hiya! It's me, ${uk.matty77o.leanline.lemy.LemyName.value}.")
        }
        Note("Safety alerts, like glucose warnings and the not eaten enough siren, keep their own sounds. Lemy's voice uses your phone's text-to-speech.")
    }
}
