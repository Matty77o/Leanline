package uk.matty77o.leanline.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import uk.matty77o.leanline.engine.Safeguards
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.SubPage

/** Shown instead of a feature that's locked for under-18s or eating-disorder history. */
@Composable
fun SafeguardLocked(title: String, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    if (!Safeguards.on(ctx)) { content(); return }
    val nav = LocalNav.current
    SubPage(title, { nav.pop() }) {
        item {
            AppCard {
                Text("🔒 Not available", style = MaterialTheme.typography.titleMedium)
                Text(Safeguards.reason(ctx), style = MaterialTheme.typography.bodyLarge)
                Note("If food or exercise is feeling hard, Beat (beateatingdisorders.org.uk) and your GP can help.")
            }
        }
    }
}
