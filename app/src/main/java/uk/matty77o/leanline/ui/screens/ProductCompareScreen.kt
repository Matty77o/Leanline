package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.net.OpenFoodFacts
import uk.matty77o.leanline.net.OpenPrices
import uk.matty77o.leanline.net.OpenPriceObservation
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f1

@Composable
fun ProductCompareScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var queryA by remember { mutableStateOf("") }
    var queryB by remember { mutableStateOf("") }
    var resultsA by remember { mutableStateOf<List<FoundProduct>>(emptyList()) }
    var resultsB by remember { mutableStateOf<List<FoundProduct>>(emptyList()) }
    var selectedA by remember { mutableStateOf<FoundProduct?>(null) }
    var selectedB by remember { mutableStateOf<FoundProduct?>(null) }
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

    fun findReportedPrices(product: FoundProduct, slot: Int) {
        if (slot == 1) { loadingPricesA = true; priceErrorA = null } else { loadingPricesB = true; priceErrorB = null }
        scope.launch {
            try {
                val found = product.barcode?.let { OpenPrices.searchUk(it) }.orEmpty()
                if (slot == 1) observationsA = found else observationsB = found
                if (found.isEmpty()) {
                    if (slot == 1) priceErrorA = "No UK price observations were found for this barcode."
                    else priceErrorB = "No UK price observations were found for this barcode."
                }
            } catch (e: Exception) {
                if (slot == 1) priceErrorA = e.message ?: "Price lookup failed."
                else priceErrorB = e.message ?: "Price lookup failed."
            } finally {
                if (slot == 1) loadingPricesA = false else loadingPricesB = false
            }
        }
    }

    fun search(slot: Int) {
        val q = if (slot == 1) queryA else queryB
        if (q.isBlank()) return
        loading = true; error = null
        scope.launch {
            try {
                val found = OpenFoodFacts.searchUk(q)
                if (slot == 1) resultsA = found else resultsB = found
                if (found.isEmpty()) error = "No UK products found for “$q”. Try the exact brand or product name."
            } catch (e: Exception) { error = e.message ?: "Product search failed" }
            loading = false
        }
    }
    fun choose(p: FoundProduct, slot: Int) {
        if (slot == 1) { selectedA = p; resultsA = emptyList(); priceA = ""; observationsA = emptyList(); priceErrorA = null } else { selectedB = p; resultsB = emptyList(); priceB = ""; observationsB = emptyList(); priceErrorB = null }
    }
    val metrics = listOf(
        "Energy" to { p: FoundProduct -> p.kcal },
        "Protein" to { p: FoundProduct -> p.protein },
        "Fat" to { p: FoundProduct -> p.fat },
        "Saturates" to { p: FoundProduct -> p.satFat },
        "Carbohydrate" to { p: FoundProduct -> p.carbs },
        "Sugars" to { p: FoundProduct -> p.sugars },
        "Fibre" to { p: FoundProduct -> p.fibre },
        "Salt" to { p: FoundProduct -> p.salt },
        "Polyols" to { p: FoundProduct -> p.polyols }
    )
    SubPage("Compare UK products", { nav.pop() }, "Exact products · per 100 g · source-labelled") {
        item {
            AppCard {
                Text("Product 1", style = MaterialTheme.typography.titleMedium)
                androidx.compose.material3.TextField(queryA, { queryA = it }, Modifier.fillMaxWidth(), label = { Text("Search first product") }, singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.PillButton(onClick = { search(1) }, enabled = queryA.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Find product 1") }
                selectedA?.let { uk.matty77o.leanline.ui.SoftPillButton(onClick = { selectedA = null }) { Text("Change: ${it.brand} ${it.name}", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } }
                resultsA.forEach { p ->
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { choose(p, 1) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${p.brand} ${p.name} · ${p.quantity ?: "pack size unknown"}", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        item {
            AppCard {
                Text("Product 2", style = MaterialTheme.typography.titleMedium)
                androidx.compose.material3.TextField(queryB, { queryB = it }, Modifier.fillMaxWidth(), label = { Text("Search second product") }, singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.PillButton(onClick = { search(2) }, enabled = queryB.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Find product 2") }
                selectedB?.let { uk.matty77o.leanline.ui.SoftPillButton(onClick = { selectedB = null }) { Text("Change: ${it.brand} ${it.name}", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } }
                resultsB.forEach { p ->
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { choose(p, 2) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${p.brand} ${p.name} · ${p.quantity ?: "pack size unknown"}", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (error != null) item { Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
        if (selectedA != null && selectedB != null) {
            item {
                AppCard {
                    Text("Nutrition comparison", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (selectedA!!.nutritionPer100ml == selectedB!!.nutritionPer100ml) {
                            "Both products are shown per 100 ${if (selectedA!!.nutritionPer100ml) "ml" else "g"}."
                        } else "Different source bases: product 1 is per 100 ${if (selectedA!!.nutritionPer100ml) "ml" else "g"} and product 2 is per 100 ${if (selectedB!!.nutritionPer100ml) "ml" else "g"}. Compare the columns separately; the figures are not directly equivalent.",
                        color = Muted, style = MaterialTheme.typography.bodySmall
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                        Text("Nutrient", modifier = Modifier.weight(1.2f), color = Muted, style = MaterialTheme.typography.labelMedium)
                        Column(Modifier.weight(0.7f)) {
                            Text(selectedA!!.name.take(16), color = Muted, style = MaterialTheme.typography.labelMedium)
                            Text("per 100 ${if (selectedA!!.nutritionPer100ml) "ml" else "g"}", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(0.7f)) {
                            Text(selectedB!!.name.take(16), color = Muted, style = MaterialTheme.typography.labelMedium)
                            Text("per 100 ${if (selectedB!!.nutritionPer100ml) "ml" else "g"}", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    metrics.forEach { (label, get) ->
                        val a = get(selectedA!!); val b = get(selectedB!!)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(label, modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium)
                            Text(a?.let { f1(it) } ?: "—", modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.bodyMedium)
                            Text(b?.let { f1(it) } ?: "—", modifier = Modifier.weight(0.7f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                AppCard {
                    Text("Product sources", style = MaterialTheme.typography.titleMedium)
                    listOf(selectedA!!, selectedB!!).forEachIndexed { i, p ->
                        Text("Product ${i + 1}: ${p.brand} ${p.name}", style = MaterialTheme.typography.bodyMedium)
                        Text("UK confirmed: ${if (p.ukConfirmed) "yes" else "no"} · ${p.reliability}", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("Nutrition basis: per 100 ${if (p.nutritionPer100ml) "ml" else "g"} · serving: ${p.servingLabel ?: "not supplied"}", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("Open Food Facts record updated: ${p.lastModifiedSec?.let { SimpleDateFormat("dd/MM/yyyy", Locale.UK).format(Date(it * 1000L)) } ?: "date not supplied"}", color = Muted, style = MaterialTheme.typography.bodySmall)
                        val enteredPrice = (if (i == 0) priceA else priceB).replace(",", ".").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                        val packSize = uk.matty77o.leanline.net.ProductPackSize.parse(p.quantity, p.nutritionPer100ml)
                        androidx.compose.material3.TextField(
                            value = if (i == 0) priceA else priceB,
                            onValueChange = { if (i == 0) priceA = it else priceB = it },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            label = { Text("Your shelf price (£) · optional") },
                            singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                        Text(
                            if (enteredPrice != null && packSize != null && packSize.amount > 0.0)
                                "Your entered price: £${"%.2f".format(Locale.UK, enteredPrice * 100.0 / packSize.amount)} per 100 ${packSize.unit}"
                            else if (enteredPrice != null)
                                "Pack size could not be matched to this product's nutrition unit, so unit price is unavailable."
                            else "Enter the price you see in store to calculate cost per 100 g/ml.",
                            color = Muted, style = MaterialTheme.typography.bodySmall
                        )
                        Text("Retailer tags: ${p.stores.takeIf { it.isNotEmpty() }?.joinToString() ?: "not supplied"}", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (selectedA != null || selectedB != null) {
            item {
                AppCard {
                    Text("Community-reported UK prices", style = MaterialTheme.typography.titleLarge)
                    Note("These are dated shopper observations from Open Food Facts Open Prices, not live supermarket prices or stock checks. Coverage varies by product and shop.")
                    listOfNotNull(selectedA, selectedB).forEach { product ->
                        val slot = if (product === selectedA) 1 else 2
                        val rows = if (slot == 1) observationsA else observationsB
                        val busy = if (slot == 1) loadingPricesA else loadingPricesB
                        val problem = if (slot == 1) priceErrorA else priceErrorB
                        Text("${product.brand} ${product.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                        uk.matty77o.leanline.ui.PillButton(
                            onClick = { findReportedPrices(product, slot) },
                            enabled = product.barcode != null && !busy,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        ) { Text(if (busy) "Checking reported prices…" else "Find reported prices") }
                        if (product.barcode == null) Text("No barcode is available for this product, so reported prices cannot be matched.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        problem?.let { Text(it, color = if (rows.isEmpty()) MaterialTheme.colorScheme.error else Muted, style = MaterialTheme.typography.bodySmall) }
                        rows.forEach { observation ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(observation.locationLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Text("£${"%.2f".format(Locale.UK, observation.price)}", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    listOfNotNull(
                                        observation.date?.let { "Observed $it" },
                                        observation.pricePer?.let { "Price per ${it.lowercase().replace('_', ' ')}" },
                                        if (observation.discounted) "Discounted" else null,
                                        observation.proofType?.let { "Evidence: ${it.lowercase().replace('_', ' ')}" }
                                    ).joinToString(" · "),
                                    color = Muted, style = MaterialTheme.typography.bodySmall
                                )
                                observation.priceWithoutDiscount?.let {
                                    Text("Regular price reported: £${"%.2f".format(Locale.UK, it)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Note("Open Food Facts does not provide a reliable live UK supermarket price or stock feed. Enter the price you see in store to calculate a unit price. Community price observations are dated and may be incomplete or out of date; they are not live offers or availability. Missing nutrient values are shown as —, not zero. Manufacturer/producer source tags are not independently verified by Lemy; other records are labelled community-submitted. Compare like-for-like units and check the pack label where accuracy matters.")
        }
    }
}
