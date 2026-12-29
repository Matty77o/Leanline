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
import androidx.compose.runtime.collectAsState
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
        uk.matty77o.leanline.ui.MoreText("Lemy's colours change for the feast days you celebrate: red and green at Christmas, teal and gold for Eid, purple and orange for Diwali and more. Lemy dresses head to toe for each one too.")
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
            if (it) uk.matty77o.leanline.motivate.LemyVoice.say(ctx, "Hiya! It's me, ${uk.matty77o.leanline.lemy.LemyName.value}.", force = true)
        }
        LemyVoiceChooser()
        Note("Safety alerts, like glucose warnings and the not eaten enough siren, keep their own sounds.")
    }
}

/** Which voice Lemy talks in: a natural AI voice through your Worker, or one of the phone's own voices. */
@Composable
private fun LemyVoiceChooser() {
    val ctx = LocalContext.current
    val V = uk.matty77o.leanline.motivate.LemyVoice
    // The natural voice is its own optional part of the Worker; it works without the photo part or friend groups.
    val worker = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) && uk.matty77o.leanline.net.FoodPhoto.feature(ctx, "voice") != false }
    val voiceOff = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) && uk.matty77o.leanline.net.FoodPhoto.feature(ctx, "voice") == false }
    var mode by remember { mutableStateOf(V.mode(ctx)) }
    var speaker by remember { mutableStateOf(V.speaker(ctx)) }
    var phoneVoice by remember { mutableStateOf(V.phoneVoice(ctx)) }
    var voices by remember { mutableStateOf(V.phoneVoices()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { V.init(ctx); kotlinx.coroutines.delay(1200); voices = V.phoneVoices() }
    val sample = "Hiya! I'm ${uk.matty77o.leanline.lemy.LemyName.value}. Fancy a little walk? I'll come with you."
    Text("Lemy's voice", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        FilterChip(selected = mode == uk.matty77o.leanline.motivate.LemyVoice.Mode.NATURAL, enabled = worker,
            onClick = { mode = uk.matty77o.leanline.motivate.LemyVoice.Mode.NATURAL; V.setMode(ctx, mode); V.say(ctx, sample, force = true) },
            label = { Text("Natural (AI)") })
        FilterChip(selected = mode == uk.matty77o.leanline.motivate.LemyVoice.Mode.PHONE,
            onClick = { mode = uk.matty77o.leanline.motivate.LemyVoice.Mode.PHONE; V.setMode(ctx, mode); V.say(ctx, sample, force = true) },
            label = { Text("Phone's voice") })
    }
    if (mode == uk.matty77o.leanline.motivate.LemyVoice.Mode.NATURAL) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            items(V.NATURAL_VOICES) { (id, label) ->
                FilterChip(selected = speaker == id, onClick = { speaker = id; V.setSpeaker(ctx, id); V.say(ctx, sample, force = true) }, label = { Text(label) })
            }
        }
        uk.matty77o.leanline.ui.MoreText("A real-sounding voice made by AI on your own Lemy Worker. Each line is made once and kept on your phone, so it's instant after that. Uses a little of your free Cloudflare allowance.", modifier = Modifier.padding(top = 6.dp))
    } else {
        if (voices.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            items(voices.take(10)) { v ->
                val label = (if (v.locale.country == "GB") "UK" else v.locale.country.ifBlank { "English" }) + " " + (voices.filter { it.locale.country == v.locale.country }.indexOf(v) + 1) +
                    (if (v.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH) " · best" else if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) " · good" else "")
                FilterChip(selected = (phoneVoice ?: voices.first().name) == v.name, onClick = { phoneVoice = v.name; V.setPhoneVoice(ctx, v.name); V.say(ctx, sample, force = true) }, label = { Text(label) })
            }
        }
        Text(if (worker) "Sounding robotic? Try another voice, or pick Natural (AI) above."
            else if (voiceOff) "Sounding robotic? Try another voice. Your Worker has the natural voice switched off: see \"Lemy's natural voice\" in the Lemy help guides."
            else "Sounding robotic? Try another voice. For a natural-sounding voice, set up your free Lemy Worker in Me → AI photos and ideas.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Me → Sound and voice: Lemy's notification sound and talking (Plus). */
@Composable
fun SoundVoiceScreen() {
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    uk.matty77o.leanline.ui.SubPage("Sound and voice", { nav.pop() }, "How ${uk.matty77o.leanline.lemy.LemyName.value} sounds") {
        item { if (plus) LemySoundCard() else PlusLocked(uk.matty77o.leanline.plus.PlusFeature.SOUNDS, Modifier.padding(horizontal = 14.dp)) }
    }
}
