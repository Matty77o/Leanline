package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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

/** Start, join, invite to or leave a friend group (challenges only). [onChanged] after joining or leaving. */
@Composable
fun FriendGroupCard(onJoined: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(FriendSync.config(ctx)) }
    var starting by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(FriendSync.status(ctx)) }
    AppCard {
        Text("👫 Friend group", style = MaterialTheme.typography.titleMedium)
        val c = cfg
        if (c == null) {
            Text("Race friends and family outside your home. A friend group only shares challenge numbers: steps, calories burnt from activity, workout minutes, distance and workouts, with your first name.",
                style = MaterialTheme.typography.bodySmall, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = { starting = true }, modifier = Modifier.weight(1f)) { Text("Start a group") }
                OutlinedButton(onClick = { joining = true }, modifier = Modifier.weight(1f)) { Text("Join with an invite") }
            }
        } else {
            Text("You're in a friend group. Send the invite to anyone you'd like to race.", style = MaterialTheme.typography.bodySmall, color = Muted)
            Button(onClick = {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, FriendSync.invite(c)), "Invite a friend"))
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Invite a friend") }
            Note("The invite holds the group's database login and code, so anyone with it can join. Only send it to people you know.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { scope.launch { status = FriendSync.syncNow(ctx); onChanged() } }, modifier = Modifier.weight(1f)) { Text("Update now") }
                TextButton(onClick = { scope.launch { FriendSync.leave(ctx); cfg = null; status = null; onChanged() } }, modifier = Modifier.weight(1f)) { Text("Leave group") }
            }
            status?.let { Note(it) }
        }
    }

    if (starting) StartGroupDialog(onDismiss = { starting = false }) { newCfg ->
        scope.launch {
            val t = HouseholdSync.test(newCfg)
            if (t.startsWith("Couldn't")) { status = t; return@launch }
            FriendSync.save(ctx, newCfg); cfg = newCfg; starting = false
            ChallengeStore.setJoined(ctx, true); status = FriendSync.syncNow(ctx); onJoined()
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
private fun StartGroupDialog(onDismiss: () -> Unit, onStart: (HouseholdSync.Config) -> Unit) {
    val ctx = LocalContext.current
    val house = remember { HouseholdSync.config(ctx) }
    var same by remember { mutableStateOf(house != null) }
    var host by remember { mutableStateOf("") }; var port by remember { mutableStateOf("3306") }
    var db by remember { mutableStateOf("") }; var user by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    val code = remember { HouseholdSync.newCode() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Start a friend group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Friend groups use a MySQL database, like household sync. Everything is encrypted with the group's own code.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                if (house != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Checkbox(same, { same = it }); Text("Use the same database as household sync", style = MaterialTheme.typography.bodyMedium)
                }
                if (!same) {
                    OutlinedTextField(host, { host = it }, label = { Text("Server address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(port, { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(db, { db = it }, label = { Text("Database name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                }
                Note("Your group code: $code. It goes in the invite, so you don't need to write it down.")
            }
        },
        confirmButton = {
            val ready = same || (host.isNotBlank() && db.isNotBlank() && user.isNotBlank() && port.toIntOrNull() != null)
            TextButton(enabled = ready, onClick = {
                onStart(if (same && house != null) house.copy(code = code) else HouseholdSync.Config(host, port.toInt(), db, user, pass, code))
            }) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun JoinGroupDialog(onDismiss: () -> Unit, onJoin: (HouseholdSync.Config) -> Unit) {
    var text by remember { mutableStateOf("") }
    val cfg = FriendSync.parseInvite(text)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Join a friend group") },
        text = {
            Column {
                Text("Paste the whole invite message your friend sent you.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                OutlinedTextField(text, { text = it }, label = { Text("Invite") }, minLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (text.isNotBlank() && cfg == null) Text("That doesn't look like a Lemy invite. Paste the whole message.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = cfg != null, onClick = { cfg?.let(onJoin) }) { Text("Join") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
