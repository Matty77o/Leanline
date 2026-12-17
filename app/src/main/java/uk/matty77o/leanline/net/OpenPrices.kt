package uk.matty77o.leanline.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Community-reported UK shelf-price observations from Open Food Facts Open Prices.
 * These are dated observations, not live retailer prices or stock availability.
 */
data class OpenPriceObservation(
    val id: Long,
    val price: Double,
    val currency: String,
    val date: String?,
    val retailer: String?,
    val town: String?,
    val discounted: Boolean,
    val priceWithoutDiscount: Double?,
    val pricePer: String?,
    val proofType: String?
) {
    val locationLabel: String
        get() = listOfNotNull(retailer?.takeIf { it.isNotBlank() }, town?.takeIf { it.isNotBlank() })
            .distinct().joinToString(" · ").ifBlank { "Shop not specified" }
}

class OpenPricesException(message: String) : Exception(message)

object OpenPrices {
    private const val BASE = "https://prices.openfoodfacts.org/api/v1"
    const val SOURCE_LABEL = "Open Food Facts Open Prices (community observations)"

    /** Pure parser: ignores malformed entries and never invents missing prices or dates. */
    fun parse(json: JSONObject): List<OpenPriceObservation> {
        val items = json.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val amount = item.optString("price").toDoubleOrNull()
                ?: return@mapNotNull null
            if (!amount.isFinite() || amount < 0.0) return@mapNotNull null
            val currency = item.optString("currency").takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (currency != "GBP") return@mapNotNull null
            val location = item.optJSONObject("location")
            val proof = item.optJSONObject("proof")
            val date = item.optString("date").takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            val withoutDiscount = item.optString("price_without_discount").toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }
            OpenPriceObservation(
                id = item.optLong("id"),
                price = amount,
                currency = currency,
                date = date,
                retailer = location?.optString("osm_name")?.takeUnless { it.isNullOrBlank() || it == "null" },
                town = location?.optString("osm_address_city")?.takeUnless { it.isNullOrBlank() || it == "null" },
                discounted = item.optBoolean("price_is_discounted", false),
                priceWithoutDiscount = withoutDiscount,
                pricePer = item.optString("price_per").takeIf { it.isNotBlank() && it != "null" },
                proofType = proof?.optString("type")?.takeIf { it.isNotBlank() }
            )
        }.sortedByDescending { it.date ?: "" }
    }

    suspend fun searchUk(barcode: String): List<OpenPriceObservation> = withContext(Dispatchers.IO) {
        val code = barcode.filter(Char::isDigit)
        if (code.length !in 8..14) return@withContext emptyList()
        val query = "product_code=${URLEncoder.encode(code, "UTF-8")}&currency=GBP" +
            "&location__osm_address_country_code=gb&ordering=-date&size=30"
        val connection = (URL("$BASE/prices/?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Leanline/1.0 (Android; https://github.com/Matty77o/Leanline)")
            setRequestProperty("Accept", "application/json")
            connectTimeout = 12000
            readTimeout = 15000
        }
        try {
            when (val status = connection.responseCode) {
                in 200..299 -> parse(JSONObject(connection.inputStream.bufferedReader().use { it.readText() }))
                404 -> emptyList()
                429, 503 -> throw OpenPricesException("Open Prices is busy. Please try again later.")
                else -> throw OpenPricesException("Open Prices returned HTTP $status.")
            }
        } finally {
            connection.disconnect()
        }
    }
}
