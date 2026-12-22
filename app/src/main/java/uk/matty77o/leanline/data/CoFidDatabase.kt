package uk.matty77o.leanline.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.zip.GZIPInputStream

data class CoFidFood(
    val code: String, val name: String, val kcal: Double, val protein: Double, val fat: Double,
    val satFat: Double, val carbs: Double, val sugars: Double, val fibre: Double?, val salt: Double,
    val traceValues: List<String>
) {
    fun toFood() = FoodEntity(
        name = name, kcal = kcal, protein = protein, fat = fat, satFat = satFat, carbs = carbs,
        sugars = sugars, fibre = fibre ?: 0.0, salt = salt, source = "COFID_2021",
        reliability = buildString {
            append("CoFID 2021 · typical analytical food-composition value · code $code")
            if (traceValues.isNotEmpty()) append(" · source trace flags: ${traceValues.joinToString()}")
            if (fibre == null) append(" · fibre not reported")
        },
        ukConfirmed = true, lastVerifiedEpochSec = null
    )
}

object CoFidDatabase {
    const val ATTRIBUTION = "Contains public sector information licensed under the Open Government Licence v3.0. Public Health England (2021), McCance and Widdowson's Composition of Foods Integrated Dataset (CoFID) 2021."
    private val lock = Any()
    @Volatile private var cache: List<CoFidFood>? = null

    suspend fun search(context: Context, query: String, limit: Int = 60): List<CoFidFood> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase(Locale.UK)
        if (q.length < 2) return@withContext emptyList()
        val all = cache ?: synchronized(lock) {
            cache ?: load(context).also { cache = it }
        }
        val terms = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        all.asSequence().filter { food ->
            val name = food.name.lowercase(Locale.UK)
            terms.all { name.contains(it) } || food.code.equals(q, true)
        }.sortedWith(compareBy<CoFidFood>({ !it.name.lowercase(Locale.UK).startsWith(q) }, { it.name.length }))
            .take(limit).toList()
    }

    /** Every CoFID food by its code (for the world recipes). */
    suspend fun byCode(context: Context): Map<String, CoFidFood> = withContext(Dispatchers.IO) {
        (cache ?: synchronized(lock) { cache ?: load(context).also { cache = it } }).associateBy { it.code }
    }

    private fun load(context: Context): List<CoFidFood> {
        // The dataset ships as plain JSON lines (the Android build tools strip ".gz" from asset names,
        // which is why opening "cofid2021.jsonl.gz" always failed). Fall back to a gzip copy if present.
        val reader = runCatching { context.assets.open("cofid2021.jsonl").bufferedReader(Charsets.UTF_8) }
            .getOrElse { GZIPInputStream(context.assets.open("cofid2021.jsonl.gz")).bufferedReader(Charsets.UTF_8) }
        return reader.useLines { lines ->
            lines.mapNotNull { line ->
                runCatching {
                    val o = JSONObject(line)
                    val trace = o.optJSONArray("traceValues")
                    CoFidFood(o.getString("code"), o.getString("name"), o.getDouble("kcal"), o.getDouble("protein"),
                        o.getDouble("fat"), o.getDouble("satFat"), o.getDouble("carbs"), o.getDouble("sugars"),
                        if (o.isNull("fibre")) null else o.optDouble("fibre"), o.getDouble("salt"),
                        if (trace == null) emptyList() else (0 until trace.length()).map { trace.getString(it) })
                }.getOrNull()
            }.toList()
        }
    }
}
