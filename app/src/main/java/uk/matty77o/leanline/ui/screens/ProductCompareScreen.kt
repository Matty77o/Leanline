package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.net.OpenFoodFacts
import uk.matty77o.leanline.net.OpenPriceObservation
import uk.matty77o.leanline.net.OpenPrices
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalDark
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.bouncyClick
import uk.matty77o.leanline.ui.d1
import uk.matty77o.leanline.ui.glassEdge

/** Each side has its own colour so it's easy to follow down the page. */
val CompareColours = listOf(OneUi.Blue, OneUi.Orange)

private fun unitOf(p: FoundProduct) = if (p.nutritionPer100ml) "ml" else "g"

/** A rough picture for a product, from its name and categories. Only decoration. */
fun productEmoji(p: FoundProduct): String {
    val t = (p.name + " " + p.categories.joinToString(" ")).lowercase(Locale.UK)
    val pairs = listOf(
        "water" to "💧", "cola" to "🥤", "soda" to "🥤", "soft-drink" to "🥤", "juice" to "🧃", "smoothie" to "🧃", "coffee" to "☕", "tea" to "🍵",
        "milk" to "🥛", "yogurt" to "🥣", "yoghurt" to "🥣", "cheese" to "🧀", "butter" to "🧈", "egg" to "🥚",
        "chocolate" to "🍫", "crisp" to "🥔", "biscuit" to "🍪", "cookie" to "🍪", "cake" to "🍰", "sweet" to "🍬", "ice cream" to "🍨",
        "cereal" to "🥣", "oat" to "🥣", "granola" to "🥣", "bread" to "🍞", "wrap" to "🌯", "pasta" to "🍝", "noodle" to "🍜", "rice" to "🍚",
        "pizza" to "🍕", "chicken" to "🍗", "beef" to "🥩", "ham" to "🥓", "bacon" to "🥓", "sausage" to "🌭", "fish" to "🐟", "tuna" to "🐟",
        "salmon" to "🐟", "bean" to "🫘", "soup" to "🍲", "sauce" to "🥫", "nut" to "🥜", "banana" to "🍌", "apple" to "🍎", "berr" to "🍓",
        "fruit" to "🍎", "salad" to "🥗", "vegetable" to "🥦", "bar" to "🍫")
    return pairs.firstOrNull { t.contains(it.first) }?.second ?: "🛒"
}

@Composable
fun ProductCompareScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val queries = remember { mutableListOf(mutableStateOf(""), mutableStateOf("")) }
    var results by remember { mutableStateOf<List<FoundProduct>>(emptyList()) }
    var selectedA by remember { mutableStateOf<FoundProduct?>(null) }
    var selectedB by remember { mutableStateOf<FoundProduct?>(null) }
    var active by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var priceA by remember { mutableStateOf("") }
    var priceB by remember { mutableStateOf("") }
    var observationsA by remember { mutableStateOf<List<OpenPriceObservation>>(emptyList()) }
    var observationsB by remember { mutableStateOf<List<OpenPriceObservation>>(emptyList()) }
    var loadingPricesA by remember { mutableStateOf(false) }
    var loadingPricesB by remember { mutableStateOf(false) }
    var priceErrorA by remember { mutableStateOf<String?>(null) }
    var priceErrorB by remember { mutableStateOf<String?>(null) }
    val selected = listOf(selectedA, selectedB)

    fun findReportedPrices(product: FoundProduct, slot: Int) {
        if (slot == 0) { loadingPricesA = true; priceErrorA = null } else { loadingPricesB = true; priceErrorB = null }
        scope.launch {
            try {
                val found = product.barcode?.let { OpenPrices.searchUk(it) }.orEmpty()
                if (slot == 0) observationsA = found else observationsB = found
                if (found.isEmpty()) {
                    if (slot == 0) priceErrorA = "No UK price observations were found for this barcode."
                    else priceErrorB = "No UK price observations were found for this barcode."
                }
            } catch (e: Exception) {
                if (slot == 0) priceErrorA = e.message ?: "Price lookup failed."
                else priceErrorB = e.message ?: "Price lookup failed."
            } finally {
                if (slot == 0) loadingPricesA = false else loadingPricesB = false
            }
        }
    }

    fun search() {
        val q = queries[active].value
        if (q.isBlank()) return
        loading = true; error = null; results = emptyList()
        scope.launch {
            try {
                val found = OpenFoodFacts.searchUk(q)
                results = found
                if (found.isEmpty()) error = "No UK products found for “$q”. Try the exact brand or product name."
            } catch (e: Exception) { error = e.message ?: "Product search failed" }
            loading = false
        }
    }
    fun choose(p: FoundProduct) {
        if (active == 0) { selectedA = p; priceA = ""; observationsA = emptyList(); priceErrorA = null }
        else { selectedB = p; priceB = ""; observationsB = emptyList(); priceErrorB = null }
        results = emptyList(); error = null
        // Move straight on to the other side if it's still empty.
        val other = 1 - active
        if ((if (other == 0) selectedA else selectedB) == null) active = other
    }
    val both = selectedA != null && selectedB != null
    val searching = !both || results.isNotEmpty() || loading || error != null

    SubPage("Compare products", { nav.pop() }, "Two UK products side by side", look = uk.matty77o.leanline.ui.Tools.Compare) {
        item { CompareSlots(selected, active) { slot -> active = slot; results = emptyList(); error = null } }
        if (searching) item {
            CompareSearch(
                slot = active, query = queries[active].value, onQuery = { queries[active].value = it },
                loading = loading, error = error, results = results, onSearch = { search() }, onPick = { choose(it) })
        } else item {
            Text("Tap either side to swap it for another product.", color = Muted, style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp))
        }
        if (both) {
            item { CompareTable(selectedA!!, selectedB!!) }
            listOf(selectedA!!, selectedB!!).forEachIndexed { i, p ->
                item {
                    CompareSource(i, p, if (i == 0) priceA else priceB) { if (i == 0) priceA = it else priceB = it }
                }
            }
        }
        if (selectedA != null || selectedB != null) item {
            AppCard {
                CardTitle("Prices shoppers reported", icon = Icons.Rounded.Sell, tint = OneUi.Green)
                Note("These are dated shopper observations from Open Food Facts Open Prices, not live supermarket prices or stock checks. Coverage varies by product and shop.",
                    Modifier.padding(bottom = 4.dp))
                selected.forEachIndexed { slot, product ->
                    if (product == null) return@forEachIndexed
                    val rows = if (slot == 0) observationsA else observationsB
                    val busy = if (slot == 0) loadingPricesA else loadingPricesB
                    val problem = if (slot == 0) priceErrorA else priceErrorB
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SideDot(slot)
                        Text("${product.brand} ${product.name}".trim(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 8.dp))
                    }
                    uk.matty77o.leanline.ui.SoftPillButton(
                        onClick = { findReportedPrices(product, slot) },
                        enabled = product.barcode != null && !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) { Text(if (busy) "Checking reported prices…" else "Find reported prices") }
                    if (product.barcode == null) Text("No barcode is available for this product, so reported prices cannot be matched.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    problem?.let { Text(it, color = if (rows.isEmpty()) MaterialTheme.colorScheme.error else Muted, style = MaterialTheme.typography.bodySmall) }
                    rows.forEach { PriceRow(it) }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Icon(Icons.Rounded.Info, null, tint = Muted, modifier = Modifier.padding(top = 10.dp, end = 10.dp).size(18.dp))
                Note("Open Food Facts does not provide a reliable live UK supermarket price or stock feed. Enter the price you see in store to calculate a unit price. Community price observations are dated and may be incomplete or out of date; they are not live offers or availability. Missing nutrient values are shown as —, not zero. Manufacturer/producer source tags are not independently verified by Lemy; other records are labelled community-submitted. Compare like-for-like units and check the pack label where accuracy matters.",
                    Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SideDot(slot: Int, size: androidx.compose.ui.unit.Dp = 10.dp) =
    Box(Modifier.size(size).clip(CircleShape).background(CompareColours[slot]))

/** The two sides with a VS badge between them. Tap a side to pick or swap its product. */
@Composable
fun CompareSlots(selected: List<FoundProduct?>, active: Int, onTap: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (0..1).forEach { slot -> CompareSlot(slot, selected[slot], active == slot, Modifier.weight(1f)) { onTap(slot) } }
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(4.dp)
            .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Text("VS", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun CompareSlot(slot: Int, product: FoundProduct?, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = CompareColours[slot]
    val dark = LocalDark.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.height(196.dp).clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tint.copy(alpha = if (dark) 0.24f else 0.15f), tint.copy(alpha = 0.03f))))
            .border(if (active) 2.dp else 1.dp, if (active) tint else glassEdge(), shape)
            .bouncyClick(onClick).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        if (product == null) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)).border(1.5.dp, tint.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center) { Text("+", fontSize = 28.sp, color = tint, fontWeight = FontWeight.Light) }
            Text("Product ${slot + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
            Text(if (active) "Search below" else "Tap to choose", style = MaterialTheme.typography.bodySmall, color = Muted)
        } else {
            uk.matty77o.leanline.ui.ToolEmoji(uk.matty77o.leanline.ui.ToolLook(productEmoji(product), tint), 52.dp)
            if (product.brand.isNotBlank()) Text(product.brand, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp))
            Text(product.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (product.brand.isNotBlank()) 0.dp else 10.dp))
            Spacer(Modifier.weight(1f))
            Text(product.kcal?.let { "${it.toInt()} kcal / 100 ${unitOf(product)}" } ?: "Energy not stated",
                style = MaterialTheme.typography.labelMedium, color = tint,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

/** Search for the side being filled, with results as rows to tap. */
@Composable
fun CompareSearch(slot: Int, query: String, onQuery: (String) -> Unit, loading: Boolean, error: String?, results: List<FoundProduct>,
                  onSearch: () -> Unit, onPick: (FoundProduct) -> Unit) {
    val tint = CompareColours[slot]
    AppCard(padding = 18.dp, modifier = Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)) {
            SideDot(slot)
            Text("Find product ${slot + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
        androidx.compose.material3.TextField(
            query, onQuery, Modifier.fillMaxWidth(),
            placeholder = { Text("Brand and product, e.g. Heinz beans") }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Muted) },
            trailingIcon = {
                Box(Modifier.padding(end = 6.dp).size(40.dp).clip(CircleShape)
                    .background(if (query.isNotBlank() && !loading) tint else MaterialTheme.colorScheme.surface)
                    .bouncyClick { if (query.isNotBlank() && !loading) onSearch() }, contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Search", tint = if (query.isNotBlank()) Color.White else Muted, modifier = Modifier.size(20.dp))
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank() && !loading) onSearch() }),
            colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = RoundedCornerShape(50))
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
        if (results.isNotEmpty()) Text("${results.size} found · tap one", style = MaterialTheme.typography.labelMedium, color = Muted,
            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp))
        results.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(20.dp)).bouncyClick { onPick(p) }.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                uk.matty77o.leanline.ui.ToolEmoji(uk.matty77o.leanline.ui.ToolLook(productEmoji(p), tint), 42.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(p.brand, p.quantity ?: "pack size unknown").filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(p.kcal?.let { "${it.toInt()}" } ?: "—", style = MaterialTheme.typography.titleMedium)
                    Text("kcal/100 ${unitOf(p)}", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
    }
}

/** Nutrients side by side, each with a pair of bars, and the lower (or, for protein and fibre, higher) value ticked. */
@Composable
fun CompareTable(a: FoundProduct, b: FoundProduct) {
    val sameBasis = a.nutritionPer100ml == b.nutritionPer100ml
    // true = lower is better, false = higher is better, null = neither.
    val metrics = listOf(
        Triple("Energy", "kcal", true) to { p: FoundProduct -> p.kcal },
        Triple("Protein", "g", false) to { p: FoundProduct -> p.protein },
        Triple("Fat", "g", true) to { p: FoundProduct -> p.fat },
        Triple("Saturates", "g", true) to { p: FoundProduct -> p.satFat },
        Triple("Carbohydrate", "g", null) to { p: FoundProduct -> p.carbs },
        Triple("Sugars", "g", true) to { p: FoundProduct -> p.sugars },
        Triple("Fibre", "g", false) to { p: FoundProduct -> p.fibre },
        Triple("Salt", "g", true) to { p: FoundProduct -> p.salt },
        Triple("Polyols", "g", null) to { p: FoundProduct -> p.polyols })
    fun better(lower: Boolean?, x: Double?, y: Double?): Int? {
        if (!sameBasis || lower == null || x == null || y == null || kotlin.math.abs(x - y) < 0.05) return null
        return if ((x < y) == lower) 0 else 1
    }
    val wins = metrics.mapNotNull { (m, get) -> better(m.third, get(a), get(b)) }
    AppCard {
        CardTitle("Side by side", trailing = if (sameBasis) "per 100 ${unitOf(a)}" else null, icon = Icons.Rounded.Verified, tint = OneUi.Teal)
        if (sameBasis && wins.isNotEmpty()) {
            val aWins = wins.count { it == 0 }; val bWins = wins.count { it == 1 }
            val lead = if (aWins == bWins) null else if (aWins > bWins) 0 else 1
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(20.dp))
                .background((lead?.let { CompareColours[it] } ?: OneUi.Teal).copy(alpha = 0.14f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (lead == null) "🤝" else "🏆", fontSize = 22.sp)
                Text(
                    if (lead == null) "Even: each comes out better on $aWins of ${wins.size}."
                    else "Product ${lead + 1} comes out better on ${maxOf(aWins, bWins)} of ${wins.size} nutrients.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
            }
        }
        if (!sameBasis) Note("Different source bases: product 1 is per 100 ${unitOf(a)} and product 2 is per 100 ${unitOf(b)}. Compare the columns separately; the figures are not directly equivalent.",
            Modifier.padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            listOf(a, b).forEachIndexed { i, p ->
                Row(Modifier.width(104.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    SideDot(i, 8.dp)
                    Text(p.name, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                }
            }
        }
        metrics.forEachIndexed { idx, (m, get) ->
            val x = get(a); val y = get(b)
            val best = better(m.third, x, y)
            val top = maxOf(x ?: 0.0, y ?: 0.0).takeIf { it > 0.0 }
            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.first, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    listOf(x, y).forEachIndexed { i, v -> ValuePill(v, m.second, best == i, Modifier.width(104.dp)) }
                }
                if (top != null) Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(x, y).forEachIndexed { i, v ->
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            if (v != null && v > 0.0) Box(Modifier.fillMaxWidth((v / top).toFloat().coerceIn(0.03f, 1f)).height(5.dp)
                                .clip(RoundedCornerShape(50)).background(CompareColours[i]))
                        }
                    }
                }
            }
            if (idx < metrics.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        }
    }
}

@Composable
private fun ValuePill(v: Double?, unit: String, best: Boolean, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterEnd) {
        Text(
            (v?.let { (if (unit == "kcal") it.toInt().toString() else d1(it)) + " " + unit } ?: "—") + if (best) " ✓" else "",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (best) FontWeight.Bold else FontWeight.Medium),
            color = if (best) OneUi.Green else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (best) OneUi.Green.copy(alpha = 0.15f) else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

/** Where one product's figures come from, plus the shelf price box for a unit price. */
@Composable
private fun CompareSource(slot: Int, p: FoundProduct, price: String, onPrice: (String) -> Unit) {
    val tint = CompareColours[slot]
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            uk.matty77o.leanline.ui.ToolEmoji(uk.matty77o.leanline.ui.ToolLook(productEmoji(p), tint), 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Product ${slot + 1}", style = MaterialTheme.typography.labelMedium, color = tint)
                Text("${p.brand} ${p.name}".trim(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(if (p.ukConfirmed) "UK confirmed" else "UK not confirmed", if (p.ukConfirmed) OneUi.Green else OneUi.Orange)
            Tag(if (p.manufacturerData) "Manufacturer tag" else "Community data", if (p.manufacturerData) OneUi.Blue else OneUi.Purple)
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.reliability, color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("Nutrition basis: per 100 ${unitOf(p)} · serving: ${p.servingLabel ?: "not supplied"}", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("Open Food Facts record updated: ${p.lastModifiedSec?.let { SimpleDateFormat("dd/MM/yyyy", Locale.UK).format(Date(it * 1000L)) } ?: "date not supplied"}",
                color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("Retailer tags: ${p.stores.takeIf { it.isNotEmpty() }?.joinToString() ?: "not supplied"}", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        val enteredPrice = price.replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val packSize = uk.matty77o.leanline.net.ProductPackSize.parse(p.quantity, p.nutritionPer100ml)
        androidx.compose.material3.TextField(
            value = price, onValueChange = onPrice,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            label = { Text("Your shelf price (£) · optional") }, prefix = { Text("£") },
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = RoundedCornerShape(18.dp))
        if (enteredPrice != null && packSize != null && packSize.amount > 0.0)
            Text("£${"%.2f".format(Locale.UK, enteredPrice * 100.0 / packSize.amount)} per 100 ${packSize.unit}",
                style = MaterialTheme.typography.titleMedium, color = tint, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        else Text(
            if (enteredPrice != null) "Pack size could not be matched to this product's nutrition unit, so unit price is unavailable."
            else "Enter the price you see in store to calculate cost per 100 g/ml.",
            color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
    }
}

@Composable
private fun PriceRow(observation: OpenPriceObservation) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(observation.locationLabel, style = MaterialTheme.typography.bodyMedium)
            Text(
                listOfNotNull(
                    observation.date?.let { "Observed $it" },
                    observation.pricePer?.let { "Price per ${it.lowercase().replace('_', ' ')}" },
                    if (observation.discounted) "Discounted" else null,
                    observation.proofType?.let { "Evidence: ${it.lowercase().replace('_', ' ')}" }
                ).joinToString(" · "),
                color = Muted, style = MaterialTheme.typography.bodySmall)
            observation.priceWithoutDiscount?.let {
                Text("Regular price reported: £${"%.2f".format(Locale.UK, it)}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("£${"%.2f".format(Locale.UK, observation.price)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp))
    }
}
