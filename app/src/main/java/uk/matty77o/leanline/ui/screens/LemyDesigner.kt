package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import uk.matty77o.leanline.lemy.LemyEyes
import uk.matty77o.leanline.lemy.LemyFur
import uk.matty77o.leanline.lemy.LemyLook
import uk.matty77o.leanline.lemy.LemyOutfit
import uk.matty77o.leanline.lemy.LemyUnlocks
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LemyIcon
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage

/**
 * Design your Lemy: fur, eyes and what he wears. Everyone starts with plain Lemy; more unlocks with days logged,
 * rewards and holidays. Shown after setup and after the update that added it, and from Me → Lemy.
 */
@Composable
fun LemyDesignerScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var look by remember { mutableStateOf(LemyLook.load(ctx)) }
    var stats by remember { mutableStateOf<uk.matty77o.leanline.lemy.LemyStats?>(null) }
    val seenSeason = remember { LemyLook.seenSeasonal(ctx) }
    val seenUnlocks = remember { LemyLook.seenUnlocks(ctx) }
    var preview by remember { mutableStateOf<LemyView?>(null) }
    LaunchedEffect(Unit) { stats = vm.lemyStats() }
    val st = stats ?: uk.matty77o.leanline.lemy.LemyStats()
    fun open(id: String) = when {
        id.startsWith("fur:") -> LemyUnlocks.furOpen(LemyFur.valueOf(id.drop(4)), st)
        id.startsWith("eyes:") -> LemyUnlocks.eyesOpen(LemyEyes.valueOf(id.drop(5)), st)
        else -> LemyUnlocks.wearOpen(LemyOutfit.valueOf(id.drop(5)), st, seenSeason)
    }
    val allIds = LemyFur.entries.map { "fur:${it.name}" } + LemyEyes.entries.map { "eyes:${it.name}" } +
        (LemyUnlocks.WEAR.map { it.first } + LemyUnlocks.HOLIDAY).map { "wear:${it.name}" }
    fun isNew(id: String) = stats != null && open(id) && id !in seenUnlocks && !id.endsWith("CLASSIC") && !id.endsWith("AMBER") && !id.endsWith("NONE")
    val lockedOut = remember { mutableStateOf(uk.matty77o.leanline.lemy.LemyNameFilter.locked(ctx)) }
    fun save() {
        val before = uk.matty77o.leanline.lemy.LemyGender.of(LemyLook.current)
        LemyLook.save(ctx, look); LemyLook.setSeenUnlocks(ctx, allIds.filter { open(it) }.toSet()); vm.lemyLookChanged()
        val after = uk.matty77o.leanline.lemy.LemyGender.of(look)
        if (after != before) vm.message.value = uk.matty77o.leanline.lemy.LemyName.value + ": " + uk.matty77o.leanline.lemy.LemyGender.line(after)
        nav.pop()
    }

    SubPage("Design your ${uk.matty77o.leanline.lemy.LemyName.value}", { LemyLook.markDesigned(ctx); nav.pop() }, "${uk.matty77o.leanline.lemy.LemyP.They} ${uk.matty77o.leanline.lemy.LemyP.v("start", "starts")} simple. Log your days to unlock more.") {
        if (lockedOut.value) {
            item(key = "locked") {
                AppCard(padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LemyIcon(64.dp, mood = Mood.SAD)
                        Text(uk.matty77o.leanline.lemy.LemyNameFilter.LOCKED, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            return@SubPage
        }
        item(key = "preview") {
            AppCard(padding = 12.dp) {
                Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFE9C7), Color(0xFFFFF7EA)))), contentAlignment = Alignment.Center) {
                    AndroidView(factory = { c -> LemyView(c).apply { cave = false; showInstantly(); mood = Mood.HAPPY; pettable = true; preview = this } },
                        update = { val (shown, _) = uk.matty77o.leanline.lemy.LemySeason.today(look)
                            it.look = shown; it.item = shown.wear; it.bodyItem = shown.body; it.neckItem = shown.neck }, modifier = Modifier.size(210.dp))
                }
                // The preview shows Lemy as he really looks today, holiday outfit and all, and says so.
                uk.matty77o.leanline.lemy.LemySeason.today(look).second?.let { s ->
                    uk.matty77o.leanline.ui.MoreText("${s.emoji} Dressed up for ${s.name} today. Your own outfit comes back after the holiday, or switch off \"Dress up for holidays\" below.", modifier = Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp))
                }
                val unlocked = allIds.count { open(it) }
                Text(if (stats == null) "" else "$unlocked of ${allIds.size} unlocked · ${st.daysLogged} days logged · best day %,d steps".format(st.bestSteps),
                    style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) ShowOffButtons(vm, look)
            }
        }
        item(key = "tricks") {
            AppCard(padding = 16.dp) {
                Text("Tricks", style = MaterialTheme.typography.titleLarge)
                Text("Tap one to watch it on ${look.name} up there. Tap ${look.name} three times anywhere in the app for a surprise.", style = MaterialTheme.typography.bodySmall, color = Muted)
                stats?.let { uk.matty77o.leanline.lemy.LemyTrick.saveOpen(ctx, it) }
                Grid(uk.matty77o.leanline.lemy.LemyTrick.entries, 3) { tr ->
                    val rule = uk.matty77o.leanline.lemy.LemyTrick.UNLOCK[tr]
                    val ok = stats != null && rule?.test?.invoke(st) == true
                    Choice(tr.label, if (ok) null else rule?.how, false, ok, false, picture = { Text(tr.emoji, fontSize = 30.sp) }) { preview?.perform(tr) }
                }
            }
        }
        item(key = "name") {
            val hasTag = remember { uk.matty77o.leanline.lemy.LemyWardrobe.hasNameTag(ctx) }
            var typed by remember { mutableStateOf(look.name) }
            var reply by remember { mutableStateOf<String?>(null) }
            AppCard(padding = 16.dp) {
                Text("Name", style = MaterialTheme.typography.titleLarge)
                if (!hasTag) {
                    Text("🔒 Find the name tag to give ${look.name} a new name. It can turn up in any drop, and it's yours for sure after 21 days logged.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                } else {
                    androidx.compose.material3.TextField(typed, { typed = it.take(uk.matty77o.leanline.lemy.LemyName.MAX) }, singleLine = true,
                        label = { Text("Name") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        uk.matty77o.leanline.ui.PillButton(onClick = {
                            when (val r = uk.matty77o.leanline.lemy.LemyNameFilter.tryName(ctx, typed)) {
                                is uk.matty77o.leanline.lemy.LemyNameFilter.Result.Accepted -> {
                                    look = look.copy(name = r.name); typed = r.name
                                    reply = "${r.name}! I love it."; preview?.mood = Mood.HAPPY; preview?.react(LemyView.Reaction.HEARTS)
                                }
                                is uk.matty77o.leanline.lemy.LemyNameFilter.Result.Refused -> {
                                    reply = uk.matty77o.leanline.lemy.LemyNameFilter.REFUSED; preview?.mood = Mood.WORRIED; typed = look.name
                                }
                                uk.matty77o.leanline.lemy.LemyNameFilter.Result.LockedOut -> { look = look.copy(name = "Lemy"); lockedOut.value = true; vm.lemyLookChanged() }
                            }
                        }, modifier = Modifier.weight(1f)) { Text("Use this name") }
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { typed = "Lemy"; look = look.copy(name = "Lemy") }) { Text("Back to Lemy") }
                    }
                    reply?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        }
        item(key = "fur") {
            AppCard(padding = 16.dp) {
                Text("Fur", style = MaterialTheme.typography.titleLarge)
                Grid(LemyFur.entries, 3) { f ->
                    val ok = open("fur:${f.name}")
                    Choice(f.label, if (ok) null else LemyUnlocks.furHow(f), look.fur == f, ok, isNew("fur:${f.name}"), picture = { Box(Modifier.size(34.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(f.light), Color(f.fur), Color(f.dark)))))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(f.spot))) }) {
                        look = look.copy(fur = f); preview?.react(LemyView.Reaction.STARS)
                    }
                }
            }
        }
        item(key = "eyes") {
            AppCard(padding = 16.dp) {
                Text("Eyes", style = MaterialTheme.typography.titleLarge)
                Grid(LemyEyes.entries, 3) { e ->
                    val ok = open("eyes:${e.name}")
                    Choice(e.label, if (ok) null else LemyUnlocks.eyesHow(e), look.eyes == e, ok, isNew("eyes:${e.name}"), picture = { Box(Modifier.size(34.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(e.iris), Color(e.deep)))))
                        Box(Modifier.size(9.dp).clip(CircleShape).background(Color.White)) }) {
                        look = look.copy(eyes = e); preview?.react(LemyView.Reaction.HEARTS)
                    }
                }
            }
        }
        item(key = "wear") {
            val owned = remember(stats) { stats?.let { uk.matty77o.leanline.lemy.LemyWardrobe.owned(ctx, it) } ?: emptySet() }
            val items = remember(owned) { owned.mapNotNull { uk.matty77o.leanline.lemy.LemyItem.parse(it) }
                .sortedWith(compareByDescending<uk.matty77o.leanline.lemy.LemyItem> { it.rarity.ordinal }.thenBy { it.outfit.ordinal }.thenBy { it.colour }) }
            var filter by remember { mutableStateOf<uk.matty77o.leanline.lemy.Rarity?>(null) }
            var slot by remember { mutableStateOf(uk.matty77o.leanline.lemy.Slot.HEAD) }
            var showAll by remember { mutableStateOf(false) }
            AppCard(padding = 16.dp) {
                Text("Wardrobe", style = MaterialTheme.typography.titleLarge)
                Text("${items.size} of %,d collected. Outfits drop as you log, walk, work out, keep streaks and earn rewards: the rarer the drop, the better the finish.".format(uk.matty77o.leanline.lemy.LemyWardrobe.ALL.size),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                // Seven slots to mix and match
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                    items(uk.matty77o.leanline.lemy.Slot.entries.size) { i -> val sl = uk.matty77o.leanline.lemy.Slot.entries[i]
                        uk.matty77o.leanline.ui.Pill(sl.label + (if (look.get(sl).outfit != LemyOutfit.NONE) " •" else ""), slot == sl) { slot = sl; showAll = false } }
                }
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp)) {
                    uk.matty77o.leanline.ui.Pill("All", filter == null) { filter = null }
                    uk.matty77o.leanline.lemy.Rarity.entries.forEach { r ->
                        uk.matty77o.leanline.ui.Pill("${r.label} ${items.count { it.rarity == r && it.outfit.slot == slot }}", filter == r) { filter = r }
                    }
                }
                val shown = (listOf(uk.matty77o.leanline.lemy.LemyItem.PLAIN) + items.filter { it.outfit.slot == slot && (filter == null || it.rarity == filter) })
                fun worn(i: uk.matty77o.leanline.lemy.LemyItem) = look.get(slot) == i
                Grid(if (showAll) shown else shown.take(30), 3) { it2 ->
                    val r = it2.rarity
                    Choice(if (it2.outfit == LemyOutfit.NONE) "Nothing" else it2.name, null, worn(it2), true, false,
                        picture = { if (it2.outfit == LemyOutfit.NONE) Text("✕", style = MaterialTheme.typography.headlineSmall, color = Muted)
                            else uk.matty77o.leanline.ui.LemyItemIcon(it2, 52.dp, look) },
                        rarity = if (it2.outfit == LemyOutfit.NONE) null else r) {
                        look = if (it2.outfit == LemyOutfit.NONE) look.cleared(slot) else look.with(it2)
                        preview?.react(if (r.ordinal >= uk.matty77o.leanline.lemy.Rarity.EPIC.ordinal) LemyView.Reaction.CONFETTI else LemyView.Reaction.STARS)
                    }
                }
                if (!showAll && shown.size > 30) uk.matty77o.leanline.ui.SoftPillButton(onClick = { showAll = true }, modifier = Modifier.fillMaxWidth()) { Text("Show all ${shown.size}") }
                val missing = (LemyUnlocks.WEAR.map { it.first } + LemyUnlocks.HOLIDAY).filter { it != LemyOutfit.NONE && it.slot == slot && uk.matty77o.leanline.lemy.LemyItem(it).id !in owned }
                if (missing.isNotEmpty()) {
                    Text("Still to unlock", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp))
                    Grid(missing, 3) { o ->
                        Choice(o.label, LemyUnlocks.wearHow(o), false, false, false, picture = { uk.matty77o.leanline.ui.LemyItemIcon(uk.matty77o.leanline.lemy.LemyItem(o), 52.dp, look) }) {}
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Dress up for holidays", style = MaterialTheme.typography.titleMedium)
                        Text("Santa hat at Christmas, a crescent for Eid, bunny ears at Easter, a tam for Burns Night… for the feast days you celebrate.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(look.seasonal, { look = look.copy(seasonal = it) })
                }
            }
        }
        item(key = "save") {
            uk.matty77o.leanline.ui.PillButton(onClick = { save() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp)) { Text("That's my ${uk.matty77o.leanline.lemy.LemyName.value}", fontSize = 17.sp) }
        }
    }
}

/** Shares the GIF, or saves it to Photos (Pictures/Lemy). */
fun shareGif(ctx: android.content.Context, f: java.io.File) {
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/gif")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Show off ${uk.matty77o.leanline.lemy.LemyName.value}")
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}
fun saveGif(ctx: android.content.Context, f: java.io.File): Boolean = runCatching {
    if (android.os.Build.VERSION.SDK_INT < 29) return false
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, f.name); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/gif")
        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Lemy")
    }
    val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    ctx.contentResolver.openOutputStream(uri)?.use { it.write(f.readBytes()) }
    true
}.getOrDefault(false)

/** The "Show off my Lemy" buttons. */
@Composable
fun ShowOffButtons(vm: AppViewModel, look: LemyLook? = null) {
    val ctx = LocalContext.current
    val busy by vm.gifBusy.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        uk.matty77o.leanline.ui.PillButton(onClick = { vm.makeLemyGif(look) { shareGif(ctx, it) } }, enabled = !busy, modifier = Modifier.weight(1f)) {
            Text(if (busy) "Making the GIF…" else "Show off my ${look?.name ?: uk.matty77o.leanline.lemy.LemyName.value}") }
        if (android.os.Build.VERSION.SDK_INT >= 29) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
            vm.makeLemyGif(look) { f -> vm.message.value = if (saveGif(ctx, f)) "Saved to Photos (Pictures/Lemy)." else "Couldn't save it." }
        }, enabled = !busy) { Text("Save") }
    }
}

@Composable
private fun <T> Grid(items: List<T>, cols: Int, cell: @Composable (T) -> Unit) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { cell(it) } }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One option: picture, name, and a lock with how to get it if it's not open yet. */
@Composable
private fun Choice(label: String, locked: String?, selected: Boolean, open: Boolean, new: Boolean, picture: @Composable () -> Unit,
                   rarity: uk.matty77o.leanline.lemy.Rarity? = null, onPick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val rc = rarity?.let { Color(it.color) }
    Box {
        Column(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(shape)
            .background(if (selected) OneUi.Orange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(if (selected) 2.5.dp else if (rc != null) 1.5.dp else 0.dp, if (selected) OneUi.Orange else rc ?: Color.Transparent, shape)
            .clickable(enabled = open) { onPick() }.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(52.dp).alpha(if (open) 1f else 0.35f), contentAlignment = Alignment.Center) { picture() }
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
            if (rarity != null) Text(rarity.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = rc!!, fontWeight = FontWeight.Bold)
            if (locked != null) Text("🔒 $locked", style = MaterialTheme.typography.labelSmall, color = Muted, textAlign = TextAlign.Center, maxLines = 2)
        }
        if (new) Text("NEW", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(50)).background(OneUi.Red).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}
