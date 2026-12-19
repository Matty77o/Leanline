package uk.matty77o.leanline.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WebRecipe(val name: String, val servings: String?, val ingredients: List<String>)

/**
 * Reads a recipe from a web page using the standard recipe markup most recipe sites publish for search engines
 * (schema.org Recipe in JSON-LD: BBC Good Food, Jamie Oliver, Tesco Real Food, Delicious and most others).
 */
object RecipeImport {
    fun fromHtml(html: String): WebRecipe? {
        val blocks = Regex("""<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).map { it.groupValues[1].trim() }
        for (b in blocks) {
            val any = runCatching { if (b.startsWith("[")) JSONArray(b) else JSONObject(b) }.getOrNull() ?: continue
            findRecipe(any)?.let { return it }
        }
        return null
    }

    private fun isRecipe(o: JSONObject): Boolean {
        val t = o.opt("@type")
        return when (t) { is String -> t.equals("Recipe", true); is JSONArray -> (0 until t.length()).any { t.optString(it).equals("Recipe", true) }; else -> false }
    }

    private fun findRecipe(node: Any?): WebRecipe? = when (node) {
        is JSONObject -> if (isRecipe(node)) toRecipe(node) else
            (node.optJSONArray("@graph")?.let { findRecipe(it) } ?: node.optJSONObject("mainEntity")?.let { findRecipe(it) })
        is JSONArray -> (0 until node.length()).firstNotNullOfOrNull { findRecipe(node.opt(it)) }
        else -> null
    }

    private fun toRecipe(o: JSONObject): WebRecipe? {
        val ing = o.optJSONArray("recipeIngredient") ?: o.optJSONArray("ingredients") ?: return null
        val list = (0 until ing.length()).map { unescape(ing.optString(it)) }.filter { it.isNotBlank() }
        if (list.isEmpty()) return null
        val y = o.opt("recipeYield").let { if (it is JSONArray) (0 until it.length()).joinToString(" ") { i -> it.optString(i) } else it?.toString() }
        return WebRecipe(unescape(o.optString("name", "Imported recipe")), y, list)
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").replace("&frac12;", "½")
        .replace("&frac14;", "¼").replace("&frac34;", "¾").replace(Regex("<[^>]+>"), "").trim()

    suspend fun fetch(url: String): WebRecipe = withContext(Dispatchers.IO) {
        require(url.startsWith("https://") || url.startsWith("http://")) { "That doesn't look like a web link." }
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Leanline/1.0")
        c.setRequestProperty("Accept", "text/html")
        c.connectTimeout = 15000; c.readTimeout = 20000
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("The site answered with error ${c.responseCode}.")
            val html = c.inputStream.bufferedReader().use { it.readText() }
            fromHtml(html) ?: throw IllegalStateException("I couldn't find a recipe on that page. Try the recipe's own page rather than a list.")
        } finally { c.disconnect() }
    }
}
