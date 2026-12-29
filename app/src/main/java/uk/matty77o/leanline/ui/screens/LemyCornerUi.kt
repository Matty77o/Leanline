package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.lemy.Backdrop
import uk.matty77o.leanline.lemy.LemyLevel
import uk.matty77o.leanline.lemy.LemyLook
import uk.matty77o.leanline.lemy.LemyName
import uk.matty77o.leanline.lemy.LemyScrapbook
import uk.matty77o.leanline.lemy.LemyStats
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.lemy.PhotoBooth
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Muted

/** Friendship level: grows with healthy habits only. */
@Composable
fun LemyFriendCard(stats: LemyStats?) {
    val s = stats ?: LemyStats()
    val xp = LemyLevel.xp(s); val lv = LemyLevel.level(xp)
    AppCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            uk.matty77o.leanline.ui.LemyIcon(52.dp, mood = Mood.HAPPY)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Friendship level $lv", style = MaterialTheme.typography.titleMedium)
                Text(LemyLevel.title(lv), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        if (lv < LemyLevel.MAX) {
            val from = LemyLevel.xpFor(lv); val to = LemyLevel.xpFor(lv + 1)
            LinearProgressIndicator(progress = { ((xp - from).toFloat() / (to - from)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(8.dp).clip(RoundedCornerShape(4.dp)))
            Text("%,d of %,d XP to level ${lv + 1}".format(xp - from, to - from), style = MaterialTheme.typography.labelMedium, color = Muted,
                modifier = Modifier.padding(top = 6.dp))
        }
        Text("Grows as you log, walk, drink water, work out, keep streaks and earn rewards. Higher levels open new photo booth backdrops.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Photo booth: Lemy in the full outfit on a backdrop, as a picture to share or save. */
@Composable
fun LemyPhotoBoothCard(vm: AppViewModel, stats: LemyStats?) {
    val ctx = LocalContext.current
    val lv = LemyLevel.level(LemyLevel.xp(stats ?: LemyStats()))
    var backdrop by remember { mutableStateOf(Backdrop.CAVE) }
    var mood by remember { mutableStateOf(Mood.HAPPY) }
    var bmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(backdrop, mood, lv) {
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { PhotoBooth.render(LemyLook.current, backdrop, mood, lv) }
    }
    fun file(): java.io.File {
        val dir = java.io.File(ctx.cacheDir, "exports").apply { mkdirs() }
        return java.io.File(dir, "${LemyName.clean(LemyLook.current.name).replace(' ', '_')}_${backdrop.name.lowercase()}.png").apply {
            outputStream().use { bmp?.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
    AppCard(padding = 16.dp) {
        Text("Photo booth", style = MaterialTheme.typography.titleLarge)
        Text("Pick a backdrop and a face, then share or save the picture.", style = MaterialTheme.typography.bodySmall, color = Muted)
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            bmp?.let { Image(it.asImageBitmap(), contentDescription = "${LemyName.value} on the ${backdrop.label} backdrop", modifier = Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
        Text("Backdrop", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)) {
            Backdrop.entries.forEach { b ->
                if (b.open(lv)) uk.matty77o.leanline.ui.Pill(b.label, backdrop == b) { backdrop = b }
                else uk.matty77o.leanline.ui.Pill("🔒 ${b.label} · Lv ${b.level}", false) { vm.message.value = "${b.label} opens at friendship level ${b.level}." }
            }
        }
        Text("Face", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)) {
            listOf(Mood.HAPPY to "Happy", Mood.CHEEKY to "Cheeky", Mood.PROUD to "Proud", Mood.SURPRISED to "Shocked", Mood.SLEEPY to "Sleepy")
                .forEach { (m, l) -> uk.matty77o.leanline.ui.Pill(l, mood == m) { mood = m } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                val f = file(); val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
                    .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share ${LemyName.value}")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }, enabled = bmp != null, modifier = Modifier.weight(1f)) { Text("Share") }
            if (android.os.Build.VERSION.SDK_INT >= 29) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                val ok = runCatching {
                    val f = file()
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, f.name); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Lemy")
                    }
                    val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                    ctx.contentResolver.openOutputStream(uri)!!.use { it.write(f.readBytes()) }
                }.isSuccess
                vm.message.value = if (ok) "Saved to Photos (Pictures/Lemy)." else "Couldn't save it."
            }, enabled = bmp != null, modifier = Modifier.weight(1f)) { Text("Save") }
        }
    }
}

/** Scrapbook: a page for each habit milestone. */
@Composable
fun LemyScrapbookCard(stats: LemyStats?) {
    val s = stats ?: LemyStats()
    var open by remember { mutableStateOf<LemyScrapbook.Page?>(null) }
    val pages = LemyScrapbook.PAGES
    AppCard(padding = 16.dp) {
        Text("${LemyName.value}'s scrapbook", style = MaterialTheme.typography.titleLarge)
        Text("${pages.count { it.test(s) }} of ${pages.size} pages filled in. Tap a page to read it.", style = MaterialTheme.typography.bodySmall, color = Muted)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        val got = p.test(s)
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (got) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { open = p }.padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (got) p.emoji else "❔", fontSize = 28.sp)
                            Text(if (got) p.title else "Not yet", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                                color = if (got) MaterialTheme.colorScheme.onSecondaryContainer else Muted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    open?.let { p ->
        val got = p.test(s)
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { open = null },
            icon = { if (got) uk.matty77o.leanline.ui.LemyIcon(64.dp, mood = Mood.PROUD) else Text("❔", fontSize = 40.sp) },
            title = { Text(if (got) "${p.emoji} ${p.title}" else "A page still to fill") },
            text = { Text(if (got) p.caption() else "${p.how} to fill in this page.") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { open = null }) { Text("Close") } })
    }
}
