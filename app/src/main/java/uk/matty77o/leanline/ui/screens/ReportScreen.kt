package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

@Composable
fun ReportScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val spans = listOf(14L, 28L, 91L)
    SubPage("Report for your doctor", { nav.pop() }, "A PDF to share with your GP or diabetes team") {
        item {
            AppCard {
                CardTitle("What's in it")
                Text("Weight trend with a chart, average calories and carbs on the days you logged, steps, exercise and sleep, and if you use a CGM: average glucose, time in range, time low and high, low episodes, and glucose before and about 2 hours after meals.",
                    style = MaterialTheme.typography.bodyMedium)
                Text("Period", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                PillRow(listOf("2 weeks", "4 weeks", "3 months"), range) { range = it }
                Button(onClick = {
                    busy = true; status = null
                    scope.launch {
                        val to = Dates.today(); val from = to - spans[range] + 1
                        runCatching { vm.buildReport(from, to) }.onSuccess { file ->
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf")
                                .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share report"))
                            status = "Report ready: ${file.name}"
                        }.onFailure { status = "Couldn't make the report: ${it.message}" }
                        busy = false
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(if (busy) "Making the PDF…" else "Create and share PDF") }
                status?.let { Note(it) }
            }
        }
        item { Note("It only shows what's in your records, with estimates labelled. No advice or insulin information is included. Your name isn't added, so you can choose who to send it to.", Modifier.padding(horizontal = 24.dp)) }
    }
}
