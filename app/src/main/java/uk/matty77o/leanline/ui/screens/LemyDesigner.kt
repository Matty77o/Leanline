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
    fun save() {
        LemyLook.save(ctx, look); LemyLook.setSeenUnlocks(ctx, allIds.filter { open(it) }.toSet()); vm.lemyLookChanged(); nav.pop()
    }

    SubPage("Design your Lemy", { LemyLook.markDesigned(ctx); nav.pop() }, "He starts simple. Log your days to unlock more.") {
        item(key = "preview") {
            AppCard(padding = 12.dp) {
                Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFE9C7), Color(0xFFFFF7EA)))), contentAlignment = Alignment.Center) {
                    AndroidView(factory = { c -> LemyView(c).apply { cave = false; showInstantly(); mood = Mood.HAPPY; pettable = true; preview = this } },
                        update = { it.look = look; it.item = look.wear }, modifier = Modifier.size(210.dp))
                }
                val unlocked = allIds.count { open(it) }
                Text(if (stats == null) "" else "$unlocked of ${allIds.size} unlocked · ${st.daysLogged} days logged · best day %,d steps".format(st.bestSteps),
                    style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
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
            var showAll by remember { mutableStateOf(false) }
            AppCard(padding = 16.dp) {
                Text("Wardrobe", style = MaterialTheme.typography.titleLarge)
                Text("${items.size} of %,d collected. Outfits drop as you log, walk, work out, keep streaks and earn rewards: the rarer the drop, the better the finish.".format(uk.matty77o.leanline.lemy.LemyWardrobe.ALL.size),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp)) {
                    uk.matty77o.leanline.ui.Pill("All", filter == null) { filter = null }
                    uk.matty77o.leanline.lemy.Rarity.entries.forEach { r ->
                        uk.matty77o.leanline.ui.Pill("${r.label} ${items.count { it.rarity == r }}", filter == r) { filter = r }
                    }
                }
                val shown = (listOf(uk.matty77o.leanline.lemy.LemyItem.PLAIN) + items.filter { filter == null || it.rarity == filter })
                Grid(if (showAll) shown else shown.take(30), 3) { it2 ->
                    val r = it2.rarity
                    Choice(if (it2.outfit == LemyOutfit.NONE) "Nothing" else it2.name, null, look.wear == it2, true, false,
                        picture = { LemyIcon(48.dp, item = it2, look = look) }, rarity = if (it2.outfit == LemyOutfit.NONE) null else r) {
                        look = look.copy(wear = it2)
                        preview?.react(if (r.ordinal >= uk.matty77o.leanline.lemy.Rarity.EPIC.ordinal) LemyView.Reaction.CONFETTI else LemyView.Reaction.STARS)
                    }
                }
                if (!showAll && shown.size > 30) androidx.compose.material3.TextButton(onClick = { showAll = true }, modifier = Modifier.fillMaxWidth()) { Text("Show all ${shown.size}") }
                val missing = (LemyUnlocks.WEAR.map { it.first } + LemyUnlocks.HOLIDAY).filter { it != LemyOutfit.NONE && uk.matty77o.leanline.lemy.LemyItem(it).id !in owned }
                if (missing.isNotEmpty()) {
                    Text("Still to unlock", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp))
                    Grid(missing, 3) { o ->
                        Choice(o.label, LemyUnlocks.wearHow(o), false, false, false, picture = { LemyIcon(48.dp, item = uk.matty77o.leanline.lemy.LemyItem(o), look = look) }) {}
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
            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp)) { Text("That's my Lemy", fontSize = 17.sp) }
        }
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
