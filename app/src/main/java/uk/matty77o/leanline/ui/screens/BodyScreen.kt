package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.MeasurementEntity
import uk.matty77o.leanline.data.ProgressPhotoEntity
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.toDoubleUk
import java.io.File
import java.util.Locale

private fun cm(v: Double) = String.format(Locale.UK, "%.1f cm", v)

@Composable
private fun Thumb(file: File, modifier: Modifier) {
    var img by remember(file.path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file.path) {
        img = withContext(Dispatchers.IO) { runCatching { uk.matty77o.leanline.body.PhotoAnalyser.load(file, 600)?.asImageBitmap() }.getOrNull() }
    }
    img?.let { Image(it, null, modifier.clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) }
}

@Composable
fun BodyScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by vm.measurements.collectAsState()
    val photos by vm.photos.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<ProgressPhotoEntity?>(null) }

    fun analyse(f: File) {
        busy = true
        scope.launch {
            val p = runCatching { vm.addPhoto(f, view == 1) }.getOrNull()
            busy = false
            if (p != null) shown = p else vm.message.value = "Couldn't read that photo"
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pending
        if (ok && f != null && f.length() > 0) analyse(f) else f?.delete()
    }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message.value = "Camera permission is needed to take a progress photo"
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val f = File(vm.progressDir(), "p-${System.currentTimeMillis()}.jpg")
            withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } } }
            analyse(f)
        }
    }
    fun takePhoto() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            camPerm.launch(android.Manifest.permission.CAMERA); return
        }
        val f = File(vm.progressDir(), "p-${System.currentTimeMillis()}.jpg")
        pending = f
        camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f))
    }

    SubPage("Measurements and photos", { nav.pop() }, "The tape and the mirror don't lie like the scales") {
        item {
            AppCard {
                CardTitle("Waist and measurements")
                val latest = list.lastOrNull { it.waistCm != null }
                val first = list.firstOrNull { it.waistCm != null }
                if (latest?.waistCm != null) {
                    KeyValue("Waist", cm(latest.waistCm), Dates.uk(latest.epochDay))
                    if (first != null && first.id != latest.id && first.waistCm != null) {
                        val d = latest.waistCm - first.waistCm
                        KeyValue("Since ${Dates.uk(first.epochDay)}", (if (d <= 0) "−" else "+") + cm(kotlin.math.abs(d)), null,
                            if (d <= 0) OneUi.Green else OneUi.Orange)
                    }
                    val ratio = latest.waistCm / m.profile.heightCm
                    KeyValue("Waist-to-height", String.format(Locale.UK, "%.2f", ratio),
                        "NHS advice: keep your waist to less than half your height (under 0.5). Yours would be under ${cm(m.profile.heightCm / 2)}.",
                        if (ratio < 0.5) OneUi.Green else OneUi.Orange)
                } else Note("Measure round your middle, halfway between your bottom rib and the top of your hips, after breathing out. Same time each week, ideally first thing.")
                uk.matty77o.leanline.ui.PillButton(onClick = { adding = true }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Add measurements") }
            }
        }
        if (list.isNotEmpty()) item {
            AppCard {
                CardTitle("History", "swipe left to delete")
                list.reversed().take(12).forEach { e ->
                    val parts = listOfNotNull(e.waistCm?.let { "waist ${cm(it)}" }, e.hipsCm?.let { "hips ${cm(it)}" }, e.chestCm?.let { "chest ${cm(it)}" },
                        e.armCm?.let { "arm ${cm(it)}" }, e.thighCm?.let { "thigh ${cm(it)}" }, e.neckCm?.let { "neck ${cm(it)}" })
                    androidx.compose.runtime.key(e.epochDay, e.hashCode()) {
                    uk.matty77o.leanline.ui.SwipeRow(removeLabel = "Delete", onRemove = { vm.deleteMeasurementWithUndo(e) }) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(Dates.uk(e.epochDay), style = MaterialTheme.typography.bodyLarge)
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                    }
                    }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Progress photos")
                Text("Kept only on this phone, in Lemy's private storage: not in your gallery, not backed up, never uploaded. ${uk.matty77o.leanline.lemy.LemyName.value} reads each one on the phone and tells you how it compares and what to do next.",
                    style = MaterialTheme.typography.bodyMedium)
                PillRow(listOf("Front", "Side"), view) { view = it }
                Note(if (view == 0) "Front on, arms a little out from your sides, phone propped at waist height 2–3 m away. Same spot, light and clothes each time."
                    else "Side on, standing tall and relaxed (no sucking in!), arms by your sides is fine.")
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.PillButton(onClick = { takePhoto() }, enabled = !busy, modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText(if (busy) "${uk.matty77o.leanline.lemy.LemyName.value}'s looking…" else "Take photo") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy,
                        modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("From gallery") }
                }
                val ofView = photos.filter { it.view == (if (view == 1) "SIDE" else "FRONT") }
                if (ofView.size >= 2) {
                    Text("Then and now", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ofView.first(), ofView.last()).forEach { p ->
                            Column(Modifier.weight(1f).clickable { shown = p }) {
                                Thumb(File(vm.progressDir(), p.file), Modifier.fillMaxWidth().aspectRatio(0.6f))
                                Text(Dates.uk(p.epochDay), style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                        }
                    }
                }
                if (ofView.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ofView.reversed().forEach { p ->
                        Column(Modifier.width(90.dp).clickable { shown = p }) {
                            Thumb(File(vm.progressDir(), p.file), Modifier.width(90.dp).height(140.dp))
                            Text(Dates.uk(p.epochDay), style = MaterialTheme.typography.labelSmall, color = Muted)
                        }
                    }
                }
            }
        }
    }

    shown?.let { p ->
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { shown = null },
            title = { Text("${uk.matty77o.leanline.lemy.LemyName.value}'s take · ${Dates.uk(p.epochDay)}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Thumb(File(vm.progressDir(), p.file), Modifier.fillMaxWidth().height(260.dp))
                    p.feedback.lines().filter { it.isNotBlank() }.forEach { l ->
                        Text((if (l.startsWith("Next: ")) "➜ " + l.removePrefix("Next: ") else "• $l"), style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                    Text("Read on your phone from the photo's outline: a rough guide, not a measurement.", style = MaterialTheme.typography.bodySmall,
                        color = Muted, modifier = Modifier.padding(top = 10.dp))
                }
            },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { shown = null }) { Text("Cheers, ${uk.matty77o.leanline.lemy.LemyName.value}") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deletePhoto(p); shown = null }) { Text("Delete photo") } })
    }

    if (adding) {
        var waist by remember { mutableStateOf("") }; var hips by remember { mutableStateOf("") }; var chest by remember { mutableStateOf("") }
        var arm by remember { mutableStateOf("") }; var thigh by remember { mutableStateOf("") }; var neck by remember { mutableStateOf("") }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { adding = false }, title = { Text("Measurements (cm)") },
            text = {
                val past by vm.measurements.collectAsState()
                fun lastOf(f: (MeasurementEntity) -> Double?) = past.lastOrNull { f(it) != null }?.let(f)?.let { "last ${uk.matty77o.leanline.ui.f0(it)} cm" }
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val waists = past.mapNotNull { it.waistCm }.takeLast(10)
                    if (waists.size >= 2) uk.matty77o.leanline.ui.MiniTrend(waists + listOfNotNull(waist.toDoubleUk()?.takeIf { it in 20.0..250.0 }),
                        OneUi.Green, caption = "Waist over your last ${waists.size} measurements", modifier = Modifier.padding(horizontal = 6.dp))
                    val fields = listOf(
                        Triple("Waist", waist, { v: String -> waist = v }) to (OneUi.Green to lastOf { it.waistCm }),
                        Triple("Hips", hips, { v: String -> hips = v }) to (OneUi.Blue to lastOf { it.hipsCm }),
                        Triple("Chest", chest, { v: String -> chest = v }) to (OneUi.Purple to lastOf { it.chestCm }),
                        Triple("Upper arm", arm, { v: String -> arm = v }) to (OneUi.Orange to lastOf { it.armCm }),
                        Triple("Thigh", thigh, { v: String -> thigh = v }) to (OneUi.Pink to lastOf { it.thighCm }),
                        Triple("Neck", neck, { v: String -> neck = v }) to (OneUi.Teal to lastOf { it.neckCm }))
                    fields.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { (f, meta) -> uk.matty77o.leanline.ui.NumberTile(f.first, f.second, f.third, "cm", meta.first, Modifier.weight(1f), hint = meta.second ?: "not measured yet") }
                        }
                    }
                    Note("Leave any blank. Only sensible values (20–250 cm) are saved.")
                }
            },
            confirmButton = {
                uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                    fun v(s: String) = s.toDoubleUk()?.takeIf { it in 20.0..250.0 }
                    val e = MeasurementEntity(epochDay = Dates.today(), waistCm = v(waist), hipsCm = v(hips), chestCm = v(chest), armCm = arm.toDoubleUk()?.takeIf { it in 15.0..80.0 },
                        thighCm = v(thigh), neckCm = neck.toDoubleUk()?.takeIf { it in 20.0..70.0 })
                    if (listOf(e.waistCm, e.hipsCm, e.chestCm, e.armCm, e.thighCm, e.neckCm).any { it != null }) { vm.saveMeasurement(e); adding = false }
                    else vm.message.value = "Nothing to save"
                }) { Text("Save") }
            },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { adding = false }) { Text("Cancel") } })
    }
}
