package uk.matty77o.leanline.lemy

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A chain's official per-item calories, bundled with the app or learned from what the apps showed. */
data class Chain(val name: String, val match: List<String>, val source: String, val items: List<MenuItem>)

object LemyChains {
    @Volatile private var cache: List<Chain>? = null

    fun parse(json: String): List<Chain> {
        val root = JSONObject(json)
        val arr = root.getJSONArray("chains")
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            val items = c.getJSONArray("items")
            Chain(c.getString("name"), c.getJSONArray("match").let { m -> (0 until m.length()).map { m.getString(it) } },
                c.optString("source"), (0 until items.length()).map { j -> items.getJSONArray(j).let { MenuItem(it.getString(0), it.getInt(1)) } })
        }
    }

    fun all(ctx: Context): List<Chain> = cache ?: runCatching {
        parse(ctx.assets.open("lemy_chains.json").bufferedReader().use { it.readText() })
    }.getOrDefault(emptyList()).also { cache = it }

    fun norm(s: String) = s.lowercase().replace("®", "").replace("™", "").replace(Regex("\\s+"), " ").trim()

    /**
     * Which chain is on screen: its name appears (restaurant header), or a menu item matches one of its items exactly.
     * As a last resort a title that contains one chain's item name (e.g. "Sausage Roll (multipack)") counts, but only if
     * exactly one chain has that item.
     */
    fun detect(texts: List<ScreenText>, chains: List<Chain>, title: String? = null): Chain? {
        val all = texts.map { norm(it.text) }
        chains.firstOrNull { c -> c.match.any { m -> val r = Regex("\\b" + Regex.escape(m)); all.any { r.containsMatchIn(it) } } }?.let { return it }
        chains.firstOrNull { c -> c.items.any { i -> norm(i.name) in all } }?.let { return it }
        val t = title?.let { norm(it) } ?: return null
        val hits = chains.filter { c -> c.items.any { i -> Regex("\\b" + Regex.escape(norm(i.name)) + "\\b").containsMatchIn(t) } }
        return hits.singleOrNull()
    }
}

/**
 * Official calories Lemy has read in the apps, remembered per chain on this phone (menu items only, nothing personal),
 * so next time he can suggest things you haven't scrolled past.
 */
class LemyLearned(private val file: File) {
    private val byChain = LinkedHashMap<String, LinkedHashMap<String, Int>>()

    init {
        runCatching {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                o.keys().forEach { chain ->
                    val arr: JSONArray = o.getJSONArray(chain)
                    val m = LinkedHashMap<String, Int>()
                    for (i in 0 until arr.length()) arr.getJSONArray(i).let { m[it.getString(0)] = it.getInt(1) }
                    byChain[chain] = m
                }
            }
        }
    }

    fun items(chain: String): List<MenuItem> = byChain[chain]?.map { MenuItem(it.key, it.value) }.orEmpty()

    fun learn(chain: String, items: List<MenuItem>) {
        if (items.isEmpty()) return
        val m = byChain.getOrPut(chain) { LinkedHashMap() }
        var changed = false
        items.forEach { if (m[it.name] != it.kcal) { m.remove(it.name); m[it.name] = it.kcal; changed = true } }
        while (m.size > 400) m.remove(m.keys.first())
        if (changed) save()
    }

    private fun save() = runCatching {
        val o = JSONObject()
        byChain.forEach { (chain, m) -> o.put(chain, JSONArray(m.map { JSONArray(listOf(it.key, it.value)) })) }
        file.writeText(o.toString())
    }
}
