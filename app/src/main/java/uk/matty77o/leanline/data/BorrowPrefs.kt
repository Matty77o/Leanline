package uk.matty77o.leanline.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.engine.CalorieBorrow

/** Calories borrowed from tomorrow, kept on this phone. Old ones are dropped after a fortnight. */
object BorrowPrefs {
    private const val PREFS = "calorie_borrow"

    fun all(ctx: Context): List<CalorieBorrow.Borrow> = runCatching {
        val arr = JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("borrows", "[]"))
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> CalorieBorrow.Borrow(o.getLong("day"), o.getDouble("kcal")) } }
    }.getOrDefault(emptyList()).filter { it.day >= Dates.today() - 14 }

    fun save(ctx: Context, list: List<CalorieBorrow.Borrow>) {
        val arr = JSONArray(list.map { JSONObject().put("day", it.day).put("kcal", it.kcal) })
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("borrows", arr.toString()).apply()
    }
}
