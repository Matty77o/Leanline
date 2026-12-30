package uk.matty77o.leanline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Everyday drink sizes, so ml is easy to guess. Typical UK sizes; a can and a pint are exact. */
val DrinkSizeList = listOf(
    Triple("💧", "Splash", 30), Triple("☕", "Small cup", 100), Triple("🫖", "Teacup", 200), Triple("🥛", "Glass", 250),
    Triple("☕", "Mug", 300), Triple("🥫", "Can", 330), Triple("🍶", "Bottle", 500), Triple("🍺", "Pint", 568),
)

/** A scrolling row of drink sizes; tap one to fill in its ml. */
@Composable
fun DrinkSizes(modifier: Modifier = Modifier, onMl: (Int) -> Unit) {
    Column(modifier) {
        Text("Roughly how much?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrinkSizeList.forEach { (emoji, name, ml) ->
                Column(Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .bouncyClick { onMl(ml) }.padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$emoji $name", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("$ml ml", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text("Typical sizes: your own cup or glass may hold more or less.", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}
