package uk.matty77o.leanline.net

import uk.matty77o.leanline.engine.PieceMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.matty77o.leanline.data.FoodEntity
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * A product as found online. Nutrients are per 100 g/ml and are null when the source doesn't state them;
 * nothing is ever filled in by guessing.
 */
data class FoundProduct(
    val barcode: String?,
    val name: String,
    val brand: String,
    val quantity: String?,
    val servingLabel: String?,
    val servingG: Double?,
    val isLiquid: Boolean,
    /** True only when the source values used for these nutrients are per 100 ml. */
    val nutritionPer100ml: Boolean,
    val kcal: Double?, val protein: Double?, val fat: Double?, val satFat: Double?,
    val carbs: Double?, val sugars: Double?, val fibre: Double?, val salt: Double?, val polyols: Double?,
    val ukConfirmed: Boolean,
    val manufacturerData: Boolean,
    val stores: List<String>,
    val imageUrl: String?,
    val lastModifiedSec: Long?,
    /** Open Food Facts category tags, general to specific (e.g. en:beverages … en:colas). */
    val categories: List<String> = emptyList()
) {
    val missing: List<String> get() = buildList {
        if (kcal == null) add("energy"); if (protein == null) add("protein"); if (fat == null) add("fat")
        if (satFat == null) add("saturates"); if (carbs == null) add("carbohydrate"); if (sugars == null) add("sugars")
        if (fibre == null) add("fibre"); if (salt == null) add("salt")
    }
    val usable get() = kcal != null && protein != null && fat != null && carbs != null
    val reliability get() = if (manufacturerData) "Manufacturer/producer source tag (via Open Food Facts; not independently verified)" else "Community-submitted (Open Food Facts)"

    /** Converts to a library food. Unstated optional nutrients are stored as 0 and named in the reliability note. */
    fun toFood(): FoodEntity {
        val notStated = missing.filter { it in listOf("saturates", "sugars", "fibre", "salt") }
        return FoodEntity(
            name = name, brand = brand, barcode = barcode, servingG = servingG, servingLabel = servingLabel, packageSize = quantity,
            isLiquid = nutritionPer100ml, kcal = kcal ?: 0.0, protein = protein ?: 0.0, fat = fat ?: 0.0, satFat = satFat ?: 0.0,
            carbs = carbs ?: 0.0, sugars = sugars ?: 0.0, fibre = fibre ?: 0.0, salt = salt ?: 0.0, polyols = polyols ?: 0.0,
            source = "OFF",
            reliability = reliability + (if (isLiquid && !nutritionPer100ml) " · liquid pack, but source nutrients are per 100 g; saved on a per-100-g basis" else "") + if (notStated.isNotEmpty()) " · not stated on source: ${notStated.joinToString()}" else "",
            ukConfirmed = ukConfirmed, imageUrl = imageUrl, lastVerifiedEpochSec = lastModifiedSec
        )
    }
}

class OffException(msg: String) : Exception(msg)

object OpenFoodFacts {
    private const val BASE = "https://uk.openfoodfacts.org"
    const val USER_AGENT = "Lemy/1.0 (Android; https://github.com/Matty77o/Lemy)"
    private const val FIELDS = "code,product_name,product_name_en,brands,quantity,serving_size,serving_quantity,nutriments," +
        "countries_tags,image_front_small_url,data_sources_tags,last_modified_t,stores,categories_tags"
    private val MANUFACTURER_MARKERS = listOf("producer", "gs1", "equadis", "agena3000", "codeonline", "salsifi", "manufacturer")

    @Volatile private var lastSearch = 0L

    private fun JSONObject.num(k: String): Double? =
        if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() && it >= 0 } else null

    /** Pure parser (unit-tested). */
    fun parse(p: JSONObject): FoundProduct? {
        val name = p.optString("product_name_en").ifBlank { p.optString("product_name") }.trim()
        if (name.isBlank()) return null
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        val qty = p.optString("quantity").takeIf { it.isNotBlank() }
        val servingLabel = p.optString("serving_size").takeIf { it.isNotBlank() }
        val liquid = (qty ?: servingLabel ?: "").lowercase().let { Regex("\\d\\s*(ml|cl|l)\\b").containsMatchIn(it) }
        // Only use per-100-ml values when the product is a liquid and the source actually
        // supplies a 100-ml nutrient basis. Never mix 100-g and 100-ml fields.
        val per100ml = liquid && listOf("energy-kcal_100ml", "energy-kj_100ml", "energy_100ml",
            "proteins_100ml", "fat_100ml", "carbohydrates_100ml").any { n.num(it) != null }
        val suffix = if (per100ml) "_100ml" else "_100g"
        fun nutrient(key: String) = n.num(key + suffix)
        val kcal = nutrient("energy-kcal") ?: nutrient("energy-kj")?.let { it / 4.184 }
            ?: nutrient("energy")?.let { it / 4.184 }
        val salt = nutrient("salt") ?: nutrient("sodium")?.let { it * 2.5 }
        val countries = p.optJSONArray("countries_tags")
        val uk = countries != null && (0 until countries.length()).any { countries.optString(it) == "en:united-kingdom" }
        val sources = p.optJSONArray("data_sources_tags")
        val mfr = sources != null && (0 until sources.length()).any { i ->
            val s = sources.optString(i).lowercase(); MANUFACTURER_MARKERS.any { s.contains(it) }
        }
        return FoundProduct(
            barcode = p.optString("code").takeIf { it.isNotBlank() },
            name = name,
            brand = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty(),
            quantity = qty, servingLabel = servingLabel,
            // No serving weight? Work it out from the label: grams written in the serving ("2 pigs in blankets (46 g)"),
            // or the calories per serving divided by the calories per 100 g.
            servingG = (p.num("serving_quantity")?.takeIf { it > 0 }
                ?: PieceMath.grams(servingLabel)
                ?: n.num("energy-kcal_serving")?.let { ks -> kcal?.takeIf { it > 0 }?.let { ks / it * 100.0 } })
                ?.takeIf { it > 0 && (!liquid || per100ml) },
            isLiquid = liquid, nutritionPer100ml = per100ml,
            kcal = kcal, protein = nutrient("proteins"), fat = nutrient("fat"), satFat = nutrient("saturated-fat"),
            carbs = nutrient("carbohydrates"), sugars = nutrient("sugars"), fibre = nutrient("fiber"), salt = salt,
            polyols = nutrient("polyols"),
            ukConfirmed = uk, manufacturerData = mfr,
            stores = p.optString("stores").split(',').map { it.trim() }.filter { it.isNotBlank() },
            imageUrl = p.optString("image_front_small_url").takeIf { it.startsWith("https://") },
            lastModifiedSec = if (p.has("last_modified_t")) p.optLong("last_modified_t") else null,
            categories = p.optJSONArray("categories_tags")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
        )
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", USER_AGENT)
        c.setRequestProperty("Accept", "application/json")
        c.connectTimeout = 15000; c.readTimeout = 20000
        try {
            val code = c.responseCode
            if (code == 429 || code == 503) throw OffException("Open Food Facts is busy (rate limit). Try again in a minute.")
            if (code == 404) return JSONObject().put("status", 0)
            if (code !in 200..299) throw OffException("Open Food Facts returned HTTP $code")
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    suspend fun byBarcode(code: String): FoundProduct? = withContext(Dispatchers.IO) {
        val clean = code.filter { it.isDigit() }
        val j = get("$BASE/api/v2/product/$clean?fields=$FIELDS")
        if (j.optInt("status") != 1) null else j.optJSONObject("product")?.let { parse(it) }
    }

    /** UK products in one Open Food Facts category (e.g. "en:colas"), most scanned first. Same 6 s spacing as text search. */
    suspend fun categoryUk(category: String): List<FoundProduct> = withContext(Dispatchers.IO) {
        val wait = 6000 - (System.currentTimeMillis() - lastSearch)
        if (wait > 0) delay(wait)
        lastSearch = System.currentTimeMillis()
        val c = URLEncoder.encode(category.removePrefix("en:"), "UTF-8")
        val url = "$BASE/cgi/search.pl?action=process&json=1&page_size=60&sort_by=unique_scans_n" +
            "&tagtype_0=categories&tag_contains_0=contains&tag_0=$c" +
            "&tagtype_1=countries&tag_contains_1=contains&tag_1=united-kingdom&fields=$FIELDS"
        val arr = get(url).optJSONArray("products") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { parse(arr.getJSONObject(it)) }.filter { it.ukConfirmed && it.kcal != null }
    }

    /** UK-only text search. Limited to 10 searches/min by Open Food Facts, so calls are spaced at least 6 s apart. */
    suspend fun searchUk(query: String): List<FoundProduct> = withContext(Dispatchers.IO) {
        val wait = 6000 - (System.currentTimeMillis() - lastSearch)
        if (wait > 0) delay(wait)
        lastSearch = System.currentTimeMillis()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$BASE/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=30&sort_by=unique_scans_n" +
            "&tagtype_0=countries&tag_contains_0=contains&tag_0=united-kingdom&fields=$FIELDS"
        val arr = get(url).optJSONArray("products") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { parse(arr.getJSONObject(it)) }.filter { it.ukConfirmed }
    }
}
