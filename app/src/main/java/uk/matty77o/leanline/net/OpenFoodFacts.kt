package uk.matty77o.leanline.net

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
    val kcal: Double?, val protein: Double?, val fat: Double?, val satFat: Double?,
    val carbs: Double?, val sugars: Double?, val fibre: Double?, val salt: Double?, val polyols: Double?,
    val ukConfirmed: Boolean,
    val manufacturerData: Boolean,
    val stores: List<String>,
    val imageUrl: String?,
    val lastModifiedSec: Long?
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
            isLiquid = isLiquid, kcal = kcal ?: 0.0, protein = protein ?: 0.0, fat = fat ?: 0.0, satFat = satFat ?: 0.0,
            carbs = carbs ?: 0.0, sugars = sugars ?: 0.0, fibre = fibre ?: 0.0, salt = salt ?: 0.0, polyols = polyols ?: 0.0,
            source = "OFF",
            reliability = reliability + if (notStated.isNotEmpty()) " · not stated on source: ${notStated.joinToString()}" else "",
            ukConfirmed = ukConfirmed, imageUrl = imageUrl, lastVerifiedEpochSec = lastModifiedSec
        )
    }
}

class OffException(msg: String) : Exception(msg)

object OpenFoodFacts {
    private const val BASE = "https://uk.openfoodfacts.org"
    const val USER_AGENT = "Leanline/1.0 (Android; https://github.com/Matty77o/leanline)"
    private const val FIELDS = "code,product_name,product_name_en,brands,quantity,serving_size,serving_quantity,nutriments," +
        "countries_tags,image_front_small_url,data_sources_tags,last_modified_t,stores"
    private val MANUFACTURER_MARKERS = listOf("producer", "gs1", "equadis", "agena3000", "codeonline", "salsifi", "manufacturer")

    @Volatile private var lastSearch = 0L

    private fun JSONObject.num(k: String): Double? =
        if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() && it >= 0 } else null

    /** Pure parser (unit-tested). */
    fun parse(p: JSONObject): FoundProduct? {
        val name = p.optString("product_name_en").ifBlank { p.optString("product_name") }.trim()
        if (name.isBlank()) return null
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        val kcal = n.num("energy-kcal_100g") ?: n.num("energy-kj_100g")?.let { it / 4.184 }
            ?: n.num("energy_100g")?.let { it / 4.184 }
        val salt = n.num("salt_100g") ?: n.num("sodium_100g")?.let { it * 2.5 }
        val countries = p.optJSONArray("countries_tags")
        val uk = countries != null && (0 until countries.length()).any { countries.optString(it) == "en:united-kingdom" }
        val sources = p.optJSONArray("data_sources_tags")
        val mfr = sources != null && (0 until sources.length()).any { i ->
            val s = sources.optString(i).lowercase(); MANUFACTURER_MARKERS.any { s.contains(it) }
        }
        val qty = p.optString("quantity").takeIf { it.isNotBlank() }
        val servingLabel = p.optString("serving_size").takeIf { it.isNotBlank() }
        val liquid = (qty ?: servingLabel ?: "").lowercase().let { Regex("\\d\\s*(ml|cl|l)\\b").containsMatchIn(it) }
        return FoundProduct(
            barcode = p.optString("code").takeIf { it.isNotBlank() },
            name = name,
            brand = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty(),
            quantity = qty, servingLabel = servingLabel,
            servingG = p.num("serving_quantity")?.takeIf { it > 0 },
            isLiquid = liquid,
            kcal = kcal, protein = n.num("proteins_100g"), fat = n.num("fat_100g"), satFat = n.num("saturated-fat_100g"),
            carbs = n.num("carbohydrates_100g"), sugars = n.num("sugars_100g"), fibre = n.num("fiber_100g"), salt = salt,
            polyols = n.num("polyols_100g"),
            ukConfirmed = uk, manufacturerData = mfr,
            stores = p.optString("stores").split(',').map { it.trim() }.filter { it.isNotBlank() },
            imageUrl = p.optString("image_front_small_url").takeIf { it.startsWith("https://") },
            lastModifiedSec = if (p.has("last_modified_t")) p.optLong("last_modified_t") else null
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
