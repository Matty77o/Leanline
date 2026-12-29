package uk.matty77o.leanline.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.LemyStory

/** Snapchat-style circles at the top of Today: only stories you haven't watched yet. Each comes back when there's a new one (next morning, evening or week). */
@Composable
fun StoryCircles() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val now = Dates.nowMinute()
    val items = remember(tick, now / 30) {
        buildList {
            if (now >= 5 * 60) add(Triple(LemyStory.Kind.MORNING, "🌅", "Morning"))
            if (now >= 17 * 60 || now < 4 * 60) add(Triple(LemyStory.Kind.EVENING, "🌙", "Evening"))
            add(Triple(LemyStory.Kind.WEEK, "📅", "Your week"))
            LemyInsights.wrappedYear()?.let { add(0, Triple(LemyStory.Kind.YEAR, "🎁", "Wrapped\n$it")) }
        }.filterNot { LemyInsights.seen(ctx, it.first) }   // like Snapchat: once watched, a story leaves the row until there's a new one
    }
    // Nothing new to watch: no row at all. (Watched stories are still in Me → Lemy's insights.)
    if (items.isEmpty()) return
    val unseen = Brush.sweepGradient(listOf(Color(0xFFCD781E), Color(0xFFE24B4A), Color(0xFFD4537E), Color(0xFFCD781E)))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items.forEach { (kind, emoji, label) ->
            val seen = LemyInsights.seen(ctx, kind)
            val ring = if (kind == LemyStory.Kind.YEAR) Brush.sweepGradient(listOf(Color(0xFF1D9E75), Color(0xFFE24B4A), Color(0xFFFAC775), Color(0xFF1D9E75))) else unseen
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp).clip(MaterialTheme.shapes.medium)
                .clickable { ctx.startActivity(StoryActivity.intent(ctx, kind)) }.padding(vertical = 2.dp)) {
                Box(Modifier.size(70.dp).then(if (seen) Modifier.border(BorderStroke(2.dp, Color.Gray.copy(alpha = 0.5f)), CircleShape) else Modifier.border(BorderStroke(3.dp, ring), CircleShape))
                    .padding(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    val mood = when (kind) { LemyStory.Kind.MORNING -> uk.matty77o.leanline.lemy.Mood.HAPPY; LemyStory.Kind.EVENING -> uk.matty77o.leanline.lemy.Mood.SLEEPY; LemyStory.Kind.WEEK -> uk.matty77o.leanline.lemy.Mood.PROUD; LemyStory.Kind.YEAR -> uk.matty77o.leanline.lemy.Mood.HAPPY }
                    androidx.compose.ui.viewinterop.AndroidView(factory = { c -> uk.matty77o.leanline.lemy.LemyView(c).apply { cave = false; this.mood = mood; showInstantly() } },
                        update = { it.mood = mood }, modifier = Modifier.size(50.dp))
                    Text(emoji, fontSize = 13.sp, modifier = Modifier.align(Alignment.BottomEnd))
                }
                Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
