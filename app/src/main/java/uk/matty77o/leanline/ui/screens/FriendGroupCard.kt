package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.sync.ChallengeStore
import uk.matty77o.leanline.sync.FriendSync
import uk.matty77o.leanline.sync.HouseholdSync
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note

/** Start, join, invite to or leave a friend group (challenges only). Needs household sync first. */
@Composable
fun FriendGroupCard(onJoined: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(FriendSync.config(ctx)) }
    var joining by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(FriendSync.status(ctx)) }
    val worker = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) }
    // Friend groups are their own optional part of the Worker; it doesn't need the AI part.
    val friendsOn = remember { uk.matty77o.leanline.net.FoodPhoto.feature(ctx, "friends") }
    AppCard {
        Text("👫 Friend group", style = MaterialTheme.typography.titleMedium)
        val c = cfg
        if (c == null) {
            uk.matty77o.leanline.ui.MoreText("Race other households too. Only your challenge numbers are shared (steps, calories burnt from activity, workout minutes, distance and workouts, with your first name), and nobody's database login is ever shared.")
            // Stacked full width, so neither label wraps or gets squashed.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                uk.matty77o.leanline.ui.PillButton(enabled = worker && friendsOn != false && !busy, onClick = {
                    busy = true
                    scope.launch {
                        runCatching { FriendSync.start(ctx) }.onSuccess { n ->
                            cfg = n; ChallengeStore.setJoined(ctx, true); status = FriendSync.syncNow(ctx); onJoined()
                        }.onFailure { status = "Couldn't start the group: ${it.message}" }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (busy) "Starting…" else "Start a group") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { joining = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Join with an invite") }
            }
            if (!worker) {
                Note("To start a group, set up your free Lemy Worker first (the same one as AI photos), then add the friends storage to it. Joining someone else's group needs nothing.")
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Connections) }) { Text("Set up the Worker") }
            } else if (friendsOn == false) Note("Your Worker doesn't have friend groups switched on yet. Add the friends storage to it (see \"Friend groups\" in the Lemy help guides), then press Test in Me → AI photos and ideas. Joining someone else's group needs nothing.")
            else Note("Your group runs on your Lemy Worker. If starting fails, add the friends storage to it: see \"Friend groups\" in the Lemy help guides.")
            status?.let { Note(it) }
        } else {
            Text("You're in a friend group. Send the invite to anyone you'd like to race.", style = MaterialTheme.typography.bodySmall, color = Muted)
            uk.matty77o.leanline.ui.PillButton(onClick = {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, FriendSync.invite(c)), "Invite a friend"))
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Invite a friend") }
            Note("The invite only has the group's address and code. No passwords or database logins.")
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scope.launch { status = FriendSync.syncNow(ctx); onChanged() } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp)) { Text("Update now") }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { scope.launch { FriendSync.leave(ctx); cfg = null; status = null; onChanged() } }, modifier = Modifier.fillMaxWidth()) { Text("Leave group") }
            status?.let { Note(it) }
        }
    }

    if (joining) JoinGroupDialog(onDismiss = { joining = false }) { newCfg ->
        scope.launch {
            FriendSync.save(ctx, newCfg); cfg = newCfg; joining = false
            ChallengeStore.setJoined(ctx, true); status = FriendSync.syncNow(ctx); onJoined()
        }
    }
}

@Composable
private fun JoinGroupDialog(onDismiss: () -> Unit, onJoin: (FriendSync.Config) -> Unit) {
    var text by remember { mutableStateOf("") }
    val cfg = FriendSync.parseInvite(text)
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text("Join a friend group") },
        text = {
            Column {
                Text("Paste the whole invite message your friend sent you.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                androidx.compose.material3.TextField(text, { text = it }, label = { Text("Invite") }, minLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                if (text.isNotBlank() && cfg == null) Text("That doesn't look like a Lemy invite. Paste the whole message.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = cfg != null, onClick = { cfg?.let(onJoin) }) { Text("Join") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}
