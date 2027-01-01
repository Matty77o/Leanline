package uk.matty77o.leanline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Each food tool's own emoji and colour, shared by the tool tiles and the top of each tool's page. */
data class ToolLook(val emoji: String, val tint: Color)

object Tools {
    val Planner = ToolLook("🗓️", OneUi.Blue)
    val Shopping = ToolLook("🛒", OneUi.Green)
    val EatingOut = ToolLook("🍽️", OneUi.Orange)
    val More = ToolLook("✨", OneUi.Purple)
    val Snap = ToolLook("📷", OneUi.Blue)
    val TakeawayOrder = ToolLook("🧾", OneUi.Amber)
    val LemyPoints = ToolLook("🥗", OneUi.Green)
    val MealExercise = ToolLook("🍕", OneUi.Orange)
    val RecipeIdeas = ToolLook("🌍", OneUi.Teal)
    val FoodInsights = ToolLook("📊", OneUi.Purple)
    val Habits = ToolLook("✅", OneUi.Green)
    val MealPlan = ToolLook("📅", OneUi.Red)
    val TakeawayNight = ToolLook("🥡", OneUi.Pink)
    val RecipeLink = ToolLook("🔗", OneUi.Blue)
    val Compare = ToolLook("⚖️", OneUi.Teal)
    val UkFoods = ToolLook("🔎", OneUi.Amber)
    val SnackGames = ToolLook("🎮", OneUi.Purple)
}

/** The emoji sat in a soft, glowing coloured bubble, so it looks part of the app rather than pasted on. */
@Composable
fun ToolEmoji(look: ToolLook, size: Dp = 48.dp, shape: androidx.compose.ui.graphics.Shape = CircleShape) {
    val dark = LocalDark.current
    Box(
        Modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(look.tint.copy(alpha = if (dark) 0.42f else 0.30f), look.tint.copy(alpha = if (dark) 0.14f else 0.10f))))
            .border(1.dp, look.tint.copy(alpha = if (dark) 0.35f else 0.25f), shape),
        contentAlignment = Alignment.Center
    ) { Text(look.emoji, fontSize = (size.value * 0.46f).sp) }
}

/** One food tool: a tinted tile with its emoji bubble and name. Every tile is the same size. */
@Composable
fun ToolTile(look: ToolLook, label: String, modifier: Modifier = Modifier, height: Dp = 112.dp, onClick: () -> Unit) {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.height(height).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .background(Brush.verticalGradient(listOf(look.tint.copy(alpha = if (dark) 0.16f else 0.10f), look.tint.copy(alpha = 0.02f))))
            .border(1.dp, glassEdge(), shape)
            .bouncyClick(onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        ToolEmoji(look, 46.dp)
        Box(Modifier.height(36.dp).padding(top = 6.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center,
                maxLines = 2, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** A grid of tool tiles, three to a row. */
@Composable
fun ToolGrid(tools: List<Pair<ToolLook, String>>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tools.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (look, label) -> ToolTile(look, label, Modifier.weight(1f)) { onPick(label) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The coloured glow and emoji at the top of a tool's page. */
@Composable
fun ToolHeaderGlow(look: ToolLook, modifier: Modifier = Modifier) {
    val dark = LocalDark.current
    Box(modifier.fillMaxWidth().height(200.dp).background(
        Brush.verticalGradient(listOf(look.tint.copy(alpha = if (dark) 0.22f else 0.14f), Color.Transparent))))
}
