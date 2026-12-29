package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.SubPage

/** One line of the release notes, split into a short headline, the detail, and what kind of change it is. */
internal data class NewsItem(val kind: Kind, val headline: String?, val body: String) {
    enum class Kind(val label: String) { NEW("New"), PLUS("Plus"), FIXED("Fixed") }

    companion object {
        private val lead = Regex("""^\*\*(.+?)\*\*\s*[.:,;]?\s*""")
        /** "**Fixed: the + buttons were blank.** With some themes…" → Fixed / "The + buttons were blank" / "With some themes…" */
        fun parse(line: String): NewsItem {
            val m = lead.find(line)
            var head = m?.groupValues?.get(1)?.trim()?.trimEnd('.', ':', ',', ';')
            var body = if (m != null) line.substring(m.range.last + 1).trim() else line.trim()
            var kind = Kind.NEW
            listOf("Fixed:" to Kind.FIXED, "Plus:" to Kind.PLUS).forEach { (p, k) ->
                if (head?.startsWith(p, ignoreCase = true) == true) { kind = k; head = head!!.substring(p.length).trim() }
                else if (head == null && body.startsWith(p, ignoreCase = true)) { kind = k; body = body.substring(p.length).trim() }
            }
            // Older notes use "Headline: the detail" without bold.
            if (head == null) {
                val c = body.indexOf(": ")
                if (c in 3..60 && body.substring(0, c).count { it == '(' } == body.substring(0, c).count { it == ')' }) {
                    head = body.substring(0, c).trim(); body = body.substring(c + 2).trim()
                }
            }
            head = head?.replaceFirstChar { it.uppercase() }
            body = body.replaceFirstChar { it.uppercase() }
            return NewsItem(kind, head?.takeIf { it.isNotBlank() }, body)
        }

        /** Any **bold** left inside the text becomes real bold, with the stars gone. */
        fun rich(text: String): AnnotatedString = buildAnnotatedString {
            text.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part) }
        }
    }
}

@Composable
private fun KindTag(kind: NewsItem.Kind) {
    val (bg, fg) = when (kind) {
        NewsItem.Kind.NEW -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        NewsItem.Kind.PLUS -> Color(0xFFF2B24F) to Color(0xFF17192B)
        NewsItem.Kind.FIXED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Text(kind.label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 3.dp))
}

/** Shown once after each feature release (2.0, 2.5…), and any time from Me. */
@Composable
fun WhatsNewScreen() {
    val nav = LocalNav.current
    SubPage("What's new in ${uk.matty77o.leanline.BuildConfig.VERSION_NAME.substringBeforeLast('.')}", { nav.pop() }, "Everything added to Lemy, all in one place") {
        WHATS_NEW.forEach { (emoji, title, lines) ->
            // New things first, then Plus, then fixes; otherwise in the order written.
            val items = lines.map(NewsItem::parse).sortedBy { it.kind.ordinal }
            item {
                AppCard {
                    CardTitle("$emoji  $title")
                    items.forEachIndexed { i, n ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        else Spacer(Modifier.padding(top = 6.dp))
                        Column(Modifier.fillMaxWidth()) {
                            val tagged = n.kind != NewsItem.Kind.NEW
                            if (tagged || n.headline != null) Row(verticalAlignment = Alignment.CenterVertically) {
                                if (tagged) KindTag(n.kind)
                                if (n.headline != null) {
                                    if (tagged) Spacer(Modifier.width(10.dp))
                                    Text(NewsItem.rich(n.headline), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                }
                            }
                            if (n.body.isNotBlank()) Text(NewsItem.rich(n.body),
                                style = if (n.headline == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                                color = if (n.headline == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = if (n.headline == null && !tagged) 0.dp else 6.dp))
                        }
                    }
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = { nav.pop() }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Let's go", fontSize = 17.sp)
            }
        }
        item { Text("Your diary, weigh-ins and settings are all kept when you update.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 28.dp)) }
    }
}
