package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage

/** What this person's report will contain, in plain words. */
fun reportContents(glucose: Boolean, hp: uk.matty77o.leanline.engine.HealthProfile?): String {
    val parts = mutableListOf("your goals and targets", "weight with a chart", "calories, protein, fibre and other nutrients", "activity, sleep and mood", "a comparison with the period before", "${uk.matty77o.leanline.lemy.LemyName.value}'s one-page summary")
    if (hp != null && (uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE in hp.goals || uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_STRENGTH in hp.goals || uk.matty77o.leanline.engine.HealthProfile.Goal.RECOMPOSITION in hp.goals)) parts += "strength sessions, sets per muscle group and strength progress"
    if (hp != null && (uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN in hp.goals || uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN_AFTER_LOSS in hp.goals)) parts += "how steady your weight has been"
    if (glucose) parts += "glucose: time in range, lows and highs, and glucose around meals"
    if (hp?.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1) parts += "your Type 1 details as you entered them"
    if (hp?.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2) parts += "your Type 2 treatment as you entered it"
    return "Made for you: " + parts.joinToString(", ") + "."
}

@Composable
fun ReportScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val spans = listOf(14L, 28L, 91L)
    val prof by vm.profile.collectAsState()
    val hp = prof?.healthProfile()
    var saved by remember { mutableStateOf(vm.savedReports()) }
    var deletingReport by remember { mutableStateOf<java.io.File?>(null) }
    // One free doctor's report a month; Plus makes it unlimited. Re-sending one you've made is always free.
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    var canMake by remember { mutableStateOf(uk.matty77o.leanline.plus.Plus.reportAvailable(ctx)) }
    val gpPrefs = remember { ctx.getSharedPreferences("doctor_report", android.content.Context.MODE_PRIVATE) }
    var gpEmail by remember { mutableStateOf(gpPrefs.getString("gp_email", "").orEmpty()) }
    val emailOk = android.util.Patterns.EMAIL_ADDRESS.matcher(gpEmail.trim()).matches()
    /** Opens your email app with the PDF attached, to your GP's address and a clear subject. */
    fun email(file: java.io.File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(gpEmail.trim()))
            .putExtra(Intent.EXTRA_SUBJECT, "Health report: " + file.nameWithoutExtension.removePrefix("Lemy report "))
            .putExtra(Intent.EXTRA_TEXT, "Hello,\n\nPlease find attached my health report from Lemy, as requested.\n\nThank you")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Email to your GP"))
    }
    fun share(file: java.io.File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share report"))
    }
    deletingReport?.let { f -> uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { deletingReport = null }, title = { Text("Delete this report?") },
        text = { Text("It's removed from this phone. Copies you've already sent aren't affected.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { f.delete(); saved = vm.savedReports(); deletingReport = null }) { Text("Delete") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { deletingReport = null }) { Text("Cancel") } }) }
    SubPage("Report for your doctor", { nav.pop() }, "A PDF to share with your GP or diabetes team") {
        item {
            AppCard {
                CardTitle("What's in it")
                Text(reportContents(prof?.glucoseRelevant() ?: true, hp), style = MaterialTheme.typography.bodyMedium)
                if (hp != null && (hp.goals.isEmpty() || hp.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.NOT_SET))
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Health) }) { Text("Add your goals and health so the report fits you") }
                Text("Period", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                PillRow(listOf("2 weeks", "4 weeks", "3 months"), range) { range = it }
                // On the phone, to hold up in the appointment.
                uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.GpView(spans[range])) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text("Show my GP on this phone")
                }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    busy = true; status = null
                    scope.launch {
                        val to = Dates.today(); val from = to - spans[range] + 1
                        runCatching { vm.buildReport(from, to) }.onSuccess { file ->
                            uk.matty77o.leanline.plus.Plus.useFreeReport(ctx); canMake = uk.matty77o.leanline.plus.Plus.reportAvailable(ctx)
                            share(file)
                            saved = vm.savedReports()
                            status = "Report ready: ${file.name}"
                        }.onFailure { status = "Couldn't make the report: ${it.message}" }
                        busy = false
                    }
                }, enabled = !busy && canMake, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (busy) "Making the PDF…" else "Create and share PDF") }
                // Email to your GP: the address stays on this phone only
                androidx.compose.material3.TextField(gpEmail, { gpEmail = it; gpPrefs.edit().putString("gp_email", it.trim()).apply() },
                    label = { Text("Your GP practice's email (optional)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    busy = true; status = null
                    scope.launch {
                        val to = Dates.today(); val from = to - spans[range] + 1
                        runCatching { vm.buildReport(from, to) }.onSuccess { file -> uk.matty77o.leanline.plus.Plus.useFreeReport(ctx); canMake = uk.matty77o.leanline.plus.Plus.reportAvailable(ctx); email(file); saved = vm.savedReports(); status = "Report ready: check the email and send it." }
                            .onFailure { status = "Couldn't make the report: ${it.message}" }
                        busy = false
                    }
                }, enabled = !busy && emailOk && canMake, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Email PDF to my GP") }
                if (!plus) {
                    Text(if (canMake) "You get one free PDF report a month, and this month's is ready to use. Show my GP on this phone is always free."
                        else "You've used this month's free report. The next one's free from ${Dates.uk(uk.matty77o.leanline.plus.Plus.nextFreeReport().toEpochDay())}, " +
                            "or get unlimited reports with Plus. Show my GP on this phone and re-sending earlier reports are always free.",
                        style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
                    if (!canMake) uk.matty77o.leanline.ui.SoftPillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Plus(uk.matty77o.leanline.plus.PlusFeature.REPORTS)) }) { Text("See Plus") }
                }
                if (!emailOk && gpEmail.isNotBlank()) Text("That doesn't look like an email address yet.", style = MaterialTheme.typography.bodySmall, color = Muted)
                status?.let { Note(it) }
            }
        }
        if (saved.isNotEmpty()) item {
            AppCard {
                CardTitle("Earlier reports")
                saved.take(10).forEach { f -> androidx.compose.runtime.key(f.name) {
                    uk.matty77o.leanline.ui.SwipeRow(removeLabel = "Delete", onRemove = { deletingReport = f }, confirmFirst = true) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(f.nameWithoutExtension.removePrefix("Lemy report "), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (emailOk) uk.matty77o.leanline.ui.SoftPillButton(onClick = { email(f) }) { Text("Email GP") }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { share(f) }) { Text("Share") }
                    }
                    }
                } }
            }
        }
        item { Note("It only shows what's in your records. Each item is marked as recorded, entered by you, or an estimate. Medication and health background follow your choices in Goals and health. Lemy never includes insulin or medication advice.", Modifier.padding(horizontal = 24.dp)) }
    }
}
