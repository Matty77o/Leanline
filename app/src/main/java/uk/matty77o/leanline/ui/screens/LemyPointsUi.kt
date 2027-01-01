package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.engine.LemyPoints
import uk.matty77o.leanline.net.LemyPointsCloud
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.f0
import java.util.Locale

/** A picture for a recipe, from what's in it (or its meal). */
fun lpEmoji(r: LemyPointsCloud.Recipe): String {
    val name = r.name.lowercase(Locale.UK)
    val all = (r.name + " " + r.ingredients.joinToString(" ") { it.name }).lowercase(Locale.UK)
    val byWord = listOf(
        "soup|broth|çorba|skink" to "🍲", "curry|masala|dal|tikka|korma" to "🍛", "prawn" to "🍤", "salmon|fish|cod|haddock|tuna|kipper|mackerel" to "🐟",
        "chicken|tavuk" to "🍗", "egg|omelette|menemen|frittata" to "🥚", "pasta|penne|spaghetti|noodle" to "🍝", "rice|risotto|pilav|congee" to "🍚",
        "burrito|fajita|quesadilla|taco|tortilla" to "🌯", "salad|salata" to "🥗", "bean|edamame|chickpea|nohut|fasulye|lentil" to "🫘",
        "strawberr|raspberr|berry|blueberr" to "🍓", "porridge|oat|weetabix|muesli" to "🥣", "toast|sandwich|tost" to "🍞", "pepper" to "🫑",
        "potato|stovies|jacket" to "🥔", "tomato" to "🍅", "cheese|quark|cottage" to "🧀", "stir-fry|stir fry" to "🥢", "yoghurt|yogurt" to "🥛",
    )
    // The name first ("quark with strawberries" is a snack, not a chicken dish), then the ingredients.
    byWord.firstOrNull { (w, _) -> Regex(w).containsMatchIn(name) }?.let { return it.second }
    byWord.firstOrNull { (w, _) -> Regex(w).containsMatchIn(all) }?.let { return it.second }
    return when (r.meal) { "breakfast" -> "🍳"; "lunch" -> "🥙"; "snack" -> "🍎"; else -> "🍽️" }
}

/** The colour of a recipe's meal (restaurant picks are teal). */
fun lpMealColour(r: LemyPointsCloud.Recipe): Color = when {
    r.place != null -> OneUi.Teal
    r.meal == "breakfast" -> OneUi.Amber
    r.meal == "lunch" -> OneUi.Green
    r.meal == "snack" -> OneUi.Pink
    else -> OneUi.Purple
}

/** A small rounded label. */
@Composable
fun LpChip(text: String, colour: Color, strong: Boolean = false) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        color = if (strong) Color.White else colour,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (strong) colour else colour.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp))
}

/** The top of LemyPoints, compact: today's count in a ring, and the last 7 days as small dots. */
@Composable
fun LpHero(mealsToday: Int, pointsToday: Double, week: List<Pair<String, Boolean>>, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val green = OneUi.Green
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(green.copy(alpha = 0.12f))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (mealsToday > 0) green else green.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Text("$mealsToday", color = if (mealsToday > 0) Color.White else green, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(if (mealsToday == 0) "No LemyPoints meals yet today" else "$mealsToday LemyPoints meal${if (mealsToday == 1) "" else "s"} today",
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (mealsToday > 0) Text("${f0(pointsToday)} LP", fontSize = 12.sp, color = Muted)
            if (week.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { (label, had) ->
                    Box(Modifier.size(20.dp).clip(CircleShape).background(if (had) green else Color.Transparent)
                        .then(if (had) Modifier else Modifier.border(1.5.dp, green.copy(alpha = 0.45f), CircleShape)), contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (had) Color.White else green.copy(alpha = 0.8f), lineHeight = 9.sp)
                    }
                }
            }
        }
    }
}

/** A segmented switch: one rounded track with the chosen part raised. */
@Composable
fun LpSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                .clickable { onSelect(i) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(o, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                    color = if (on) MaterialTheme.colorScheme.onSurface else Muted)
            }
        }
    }
}

/** A small filter chip. */
@Composable
fun LpFilter(text: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) accent else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp))
}

/** A slim search box. */
@Composable
fun LpSearch(value: String, onChange: (String) -> Unit, hint: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🔍", fontSize = 14.sp)
        Box(Modifier.weight(1f).padding(start = 10.dp)) {
            if (value.isEmpty()) Text(hint, fontSize = 14.sp, color = Muted, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Text("✕", fontSize = 14.sp, color = Muted, modifier = Modifier.clickable { onChange("") }.padding(start = 8.dp))
    }
}

/** A small, quiet empty message. */
@Composable
fun LpEmpty(emoji: String, title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 30.sp)
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Text(body, fontSize = 13.sp, color = Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A row of filter chips that scrolls sideways instead of wrapping. */
@Composable
fun LpChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** A recipe as a tile: a coloured picture area with its points, then the name and the basics. */
@Composable
fun LpTile(r: LemyPointsCloud.Recipe, modifier: Modifier = Modifier, note: String? = null, onClick: () -> Unit) {
    val n = r.perPortion
    val c = lpMealColour(r)
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(70.dp).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text(lpEmoji(r), fontSize = 30.sp)
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { LpChip("${LemyPoints.shown(r.points, n.kcal)} LP", lpColour(r.points, n.kcal), strong = true) }
            if (r.place != null) Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { LpChip(r.place!!, OneUi.Teal) }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(r.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                minLines = 2, lineHeight = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                Text("${f0(n.kcal)} kcal" + (if (r.minutes > 0) " · ${r.minutes}m" else ""), fontSize = 12.sp, color = Muted, maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false))
                if (r.ratings > 0) { Text("  ★", color = OneUi.Amber, fontSize = 12.sp); Text(uk.matty77o.leanline.ui.d1(r.stars), fontSize = 12.sp, color = Muted) }
            }
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = OneUi.Red, modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}

/** Two tiles a row. */
@Composable
fun LpTileRow(pair: List<LemyPointsCloud.Recipe>, note: (LemyPointsCloud.Recipe) -> String? = { null }, onClick: (LemyPointsCloud.Recipe) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pair.forEach { r -> LpTile(r, Modifier.weight(1f), note(r)) { onClick(r) } }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** The top of a recipe: its picture, name, who made it and the key numbers. */
@Composable
fun LpDetailHeader(r: LemyPointsCloud.Recipe) {
    val n = r.perPortion
    val c = lpMealColour(r)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(c.copy(alpha = 0.14f)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                Text(lpEmoji(r), fontSize = 42.sp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("${LemyPoints.shown(r.points, n.kcal)}", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = lpColour(r.points, n.kcal), lineHeight = 40.sp)
                Text("LemyPoints a portion", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LpChip("${f0(n.kcal)} kcal", c)
            LpChip("${uk.matty77o.leanline.ui.d1(LemyPoints.per100Kcal(n))} per 100 kcal", lpColour(r.points, n.kcal))
            if (r.minutes > 0) LpChip("${r.minutes} min", c)
            if (r.place == null && r.portions > 1) LpChip("Serves ${r.portions}", c)
            LpChip(r.meal.replaceFirstChar { it.uppercase() }, c)
        }
        if (r.ratings > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
            Stars(r.stars, 16); Text("  ${uk.matty77o.leanline.ui.d1(r.stars)} from ${r.ratings} rating${if (r.ratings == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

/** What makes the points: what adds them and what takes them off, as bars. */
@Composable
fun LpBreakdown(r: LemyPointsCloud.Recipe) {
    val n = r.perPortion
    val b = LemyPoints.breakdown(n)
    val adds = listOf(Triple("Calories", b.energy, Color(0xFF8E8E93)), Triple("Sat fat", b.satFat, OneUi.Red),
        Triple("Sugar", b.sugars, OneUi.Pink), Triple("Salt", b.salt, OneUi.Amber)).filter { it.second >= 0.05 }
    val takes = listOf(Triple("Protein", b.protein, OneUi.Blue), Triple("Fibre", b.fibre, OneUi.Green)).filter { it.second >= 0.05 }
    val top = adds.sumOf { it.second }.coerceAtLeast(0.1)
    Column {
        Text("Where the points come from", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        BarLine("Adds", "+${uk.matty77o.leanline.ui.d1(adds.sumOf { it.second })}", adds, top)
        if (takes.isNotEmpty()) { Spacer(Modifier.height(10.dp)); BarLine("Takes off", "−${uk.matty77o.leanline.ui.d1(takes.sumOf { it.second })}", takes, top) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            (adds + takes).forEach { (l, v, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                    Text(" $l ${uk.matty77o.leanline.ui.d1(v)}", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
            }
        }
        val grams = listOf("Protein" to n.protein, "Fibre" to n.fibre, "Sat fat" to n.satFat, "Sugar" to n.sugars, "Salt" to n.salt)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            grams.forEach { (l, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${uk.matty77o.leanline.ui.d1(v)} g", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(l, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BarLine(label: String, value: String, parts: List<Triple<String, Double, Color>>, top: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.width(72.dp))
        Row(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            parts.forEach { (_, v, c) -> Box(Modifier.weight((v / top).toFloat().coerceAtLeast(0.001f)).height(14.dp).background(c)) }
            val rest = (1 - parts.sumOf { it.second } / top).toFloat()
            if (rest > 0.001f) Spacer(Modifier.weight(rest))
        }
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp).padding(start = 8.dp), maxLines = 1)
    }
}

/** Ingredients, as a tidy list. */
@Composable
fun LpIngredients(r: LemyPointsCloud.Recipe) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Ingredients", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("makes ${r.portions}", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Spacer(Modifier.height(6.dp))
        r.ingredients.forEachIndexed { i, ing ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(lpMealColour(r)))
                Text(ing.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                Text("${f0(ing.grams)} g", style = MaterialTheme.typography.bodyLarge, color = Muted)
            }
            if (i < r.ingredients.size - 1) Box(Modifier.fillMaxWidth().height(0.5.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
        }
    }
}

/** The method as numbered steps. */
@Composable
fun LpMethod(steps: List<String>, colour: Color) {
    Column {
        Text("Method", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(top = 12.dp)) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(colour.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", fontWeight = FontWeight.Bold, color = colour, fontSize = 13.sp)
                }
                Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp, top = 3.dp))
            }
        }
    }
}
