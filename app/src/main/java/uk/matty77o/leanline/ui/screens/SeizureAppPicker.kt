package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.SeizureAppBlock
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi

/** Choose the workout apps that are blocked (opening and notifications) for 48 hours after a seizure. */
@Composable
fun SeizureAppPicker(title: String = "Block after a seizure", onClose: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { SeizureAppBlock.installedApps(ctx).sortedWith(compareBy({ !SeizureAppBlock.looksLikeFitness(it) }, { it.label.lowercase() })) }
    var chosen by remember { mutableStateOf(SeizureAppBlock.blocked(ctx)) }
    val lemyOn = remember { uk.matty77o.leanline.lemy.LemyService.running }
    val notifOn = remember { notificationAccess(ctx) }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column {
                Text(if (title == "Block after a seizure") "For 48 hours after a seizure (and while your sugar is low, if you have diabetes), ticked apps go straight back to the home screen if opened, and their notifications and reminders are cleared."
                    else "While your sugar is low and for 30 minutes after, ticked apps go straight back to the home screen if opened, and their notifications and reminders are cleared.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                if (!lemyOn) Text("Turn on ${uk.matty77o.leanline.lemy.LemyName.value} (accessibility) to block opening them.", style = MaterialTheme.typography.bodySmall, color = OneUi.Orange,
                    modifier = Modifier.padding(top = 6.dp).clickable { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
                if (!notifOn) Text("Allow notification access to block their notifications.", style = MaterialTheme.typography.bodySmall, color = OneUi.Orange,
                    modifier = Modifier.padding(top = 6.dp).clickable { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(apps, key = { it.pkg }) { a ->
                        Row(Modifier.fillMaxWidth().clickable { chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(a.pkg in chosen, { chosen = if (it) chosen + a.pkg else chosen - a.pkg })
                            Text(a.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { SeizureAppBlock.set(ctx, chosen); onClose() }) { Text("Save") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Cancel") } })
}

private fun notificationAccess(ctx: Context): Boolean =
    androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
