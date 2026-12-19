package uk.matty77o.leanline.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.engine.TakeawayPlan

/** Planned takeaway nights, kept on this phone. Old ones are dropped a week after the night. */
object TakeawayPrefs {
    private const val PREFS = "takeaway_nights"

    fun all(ctx: Context): List<TakeawayPlan.Plan> = runCatching {
        val arr = JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("plans", "[]"))
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> TakeawayPlan.Plan(o.getLong("day"), o.getDouble("kcal"), o.getLong("created")) } }
    }.getOrDefault(emptyList()).filter { it.day >= Dates.today() - 7 }

    fun save(ctx: Context, plans: List<TakeawayPlan.Plan>) {
        val arr = JSONArray(plans.sortedBy { it.day }.map { JSONObject().put("day", it.day).put("kcal", it.extraKcal).put("created", it.createdDay) })
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("plans", arr.toString()).apply()
    }
}
