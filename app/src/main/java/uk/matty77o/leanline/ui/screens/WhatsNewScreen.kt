package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.SubPage

/** Shown once after each feature release (2.0, 2.5…), and any time from Me. */
@Composable
fun WhatsNewScreen() {
    val nav = LocalNav.current
    SubPage("What's new in ${uk.matty77o.leanline.BuildConfig.VERSION_NAME.substringBeforeLast('.')}", { nav.pop() }, "Everything added to Leanline, all in one place") {
        WHATS_NEW.forEach { (emoji, title, items) ->
            item {
                AppCard {
                    CardTitle("$emoji  $title")
                    items.forEach { line ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(18.dp))
                            Text(line, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        item {
            Button(onClick = { nav.pop() }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Let's go", fontSize = 17.sp)
            }
        }
        item { Text("Your data and settings carried over from 1.x.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 28.dp)) }
    }
}
