package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.lemy.HomeLemy
import uk.matty77o.leanline.lemy.LemyLook
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Muted

/** Plus: put your own Lemy (outfit and name) on the home screen. */
@Composable
fun HomeLemyCard(vm: AppViewModel) {
    val ctx = LocalContext.current
    val look = LemyLook.current
    val state = ctx.getSharedPreferences("live_icon", android.content.Context.MODE_PRIVATE).getString("current", "p0") ?: "p0"
    val icon = remember(look, state) { HomeLemy.icon(look, state).asImageBitmap() }
    var pinned by remember(look) { mutableStateOf(HomeLemy.isPinned(ctx)) }
    AppCard(modifier = Modifier.padding(horizontal = 14.dp), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(icon, contentDescription = "${look.name} as a home-screen icon", modifier = Modifier.size(64.dp).clip(CircleShape))
            Column(Modifier.weight(1f)) {
                Text("🏠 ${look.name} on your home screen", style = MaterialTheme.typography.titleSmall)
                Text(if (pinned) "${look.name} is on your home screen. New outfits, names and today's calorie ring show up there by themselves."
                     else "Add ${look.name} to your home screen in today's outfit, with their name underneath. ${look.name} watches today's calorie ring, just like the app icon. Tap to open the app.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        if (!pinned) uk.matty77o.leanline.ui.PillButton(onClick = {
            val asked = HomeLemy.pin(ctx)
            vm.message.value = if (asked) "Your phone will ask where to put ${look.name}." else "Your home screen app doesn't let apps add icons. Try a different launcher, or long-press the app icon instead."
            pinned = HomeLemy.isPinned(ctx)
        }, enabled = HomeLemy.supported(ctx), modifier = Modifier.padding(top = 12.dp)) { Text("Add ${look.name} to home screen") }
    }
}
