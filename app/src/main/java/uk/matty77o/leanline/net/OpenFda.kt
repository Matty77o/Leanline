package uk.matty77o.leanline.net

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.matty77o.leanline.engine.MedWeight
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Looks up a medicine's official US label on openFDA (the US Food and Drug Administration's public database) and reads
 * what its side-effect sections say about weight. Only the medicine name is sent, and only when you tap Look up.
 * Results are kept on the phone so each medicine is looked up once.
 */
object OpenFda {
    private const val P = "med_labels"

    fun cached(ctx: Context, name: String): MedWeight.Info? = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString(name, null)?.let {
        runCatching { val j = JSONObject(it); MedWeight.Info(name, MedWeight.Effect.valueOf(j.getString("e")), j.getString("d"), j.getString("s")) }.getOrNull()
    }

    private fun save(ctx: Context, i: MedWeight.Info) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit()
        .putString(i.name, JSONObject().put("e", i.effect.name).put("d", i.detail).put("s", i.source).toString()).apply()

    suspend fun lookUp(ctx: Context, name: String): MedWeight.Info = withContext(Dispatchers.IO) {
        val us = MedWeight.US[name] ?: name
        val q = "openfda.generic_name:\"$us\"+openfda.brand_name:\"$us\"+openfda.substance_name:\"$us\""
        val url = "https://api.fda.gov/drug/label.json?search=" + URLEncoder.encode(q, "UTF-8").replace("%2B", "+") + "&limit=1"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        val info = try {
            when (val code = c.responseCode) {
                404 -> MedWeight.Info(name, MedWeight.Effect.UNKNOWN, "No label found under that name. Check the spelling, or try the generic name.", "openFDA")
                in 200..299 -> {
                    val r = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("results").getJSONObject(0)
                    val text = listOf("adverse_reactions", "warnings_and_cautions", "warnings", "precautions").joinToString(" ") { k ->
                        r.optJSONArray(k)?.let { a -> (0 until a.length()).joinToString(" ") { a.optString(it) } } ?: "" }
                    val (effect, phrases) = MedWeight.fromLabel(text)
                    MedWeight.Info(name, effect,
                        if (phrases.isEmpty()) "Its label doesn't list weight or appetite changes as side effects."
                        else "Its label lists ${phrases.joinToString(", ")} among possible side effects. That doesn't mean it's likely.",
                        "US medicine label (openFDA)")
                }
                else -> throw IllegalStateException("openFDA returned HTTP $code")
            }
        } finally { c.disconnect() }
        if (info.effect != MedWeight.Effect.UNKNOWN || info.detail.startsWith("Its label")) save(ctx, info)
        info
    }

    /** Built-in evidence first, then any label already looked up. */
    fun all(ctx: Context, meds: List<String>): List<MedWeight.Info> =
        MedWeight.offline(meds).map { i -> if (i.source.isEmpty()) cached(ctx, i.name) ?: i else i }
}
