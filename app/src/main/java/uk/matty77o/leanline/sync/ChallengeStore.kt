package uk.matty77o.leanline.sync

import android.content.Context
import org.json.JSONObject
import uk.matty77o.leanline.engine.Challenges

/**
 * Household challenges on this phone: whether you've joined (which shares your daily step totals, nothing else,
 * with your household), a random id for this phone, and the other phones' steps from the last sync.
 */
object ChallengeStore {
    private const val P = "challenges"
    private fun p(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun joined(ctx: Context) = p(ctx).getBoolean("joined", false) && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
    fun setJoined(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("joined", on && !uk.matty77o.leanline.engine.Safeguards.on(ctx)).apply()
        if (!on) p(ctx).edit().remove("others").apply()
        HouseholdSync.soon(ctx)
    }

    fun myId(ctx: Context): String = p(ctx).getString("me", null) ?: java.util.UUID.randomUUID().toString().take(12).also { p(ctx).edit().putString("me", it).apply() }

    /** uid "<phone id>:<epoch day>" → body {"name", "steps"} */
    fun saveOthers(ctx: Context, recs: Map<String, String>) = p(ctx).edit().putString("others", JSONObject(recs).toString()).apply()

    fun others(ctx: Context): List<Challenges.Member> {
        val j = runCatching { JSONObject(p(ctx).getString("others", "{}")!!) }.getOrNull() ?: return emptyList()
        data class Row(val id: String, val day: Long, val name: String, val steps: Int)
        val rows = j.keys().asSequence().mapNotNull { uid ->
            val id = uid.substringBefore(':'); val day = uid.substringAfter(':').toLongOrNull() ?: return@mapNotNull null
            val b = runCatching { JSONObject(j.getString(uid)) }.getOrNull() ?: return@mapNotNull null
            Row(id, day, b.optString("name", "Someone"), b.optInt("steps", 0))
        }.toList()
        return rows.groupBy { it.id }.map { (id, l) -> Challenges.Member(id, l.maxBy { it.day }.name, l.associate { it.day to it.steps }) }
    }
}
