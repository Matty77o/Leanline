package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.FeastDays

/** Which feast days count on this phone. Until someone changes it, it's the defaults for the phone's region. */
object FeastPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("feast_days", Context.MODE_PRIVATE)

    fun region(): String = java.util.Locale.getDefault().country.ifBlank { "GB" }

    fun chosen(ctx: Context): Set<String>? = p(ctx).getStringSet("on", null)?.toSet()

    /** Loads the choice into the engine. Called when the app starts. */
    fun apply(ctx: Context) { FeastDays.chosen = chosen(ctx) }

    fun set(ctx: Context, id: String, on: Boolean) {
        val now = (chosen(ctx) ?: FeastDays.defaultsFor(region())).let { if (on) it + id else it - id }
        p(ctx).edit().putStringSet("on", now).apply()
        FeastDays.chosen = now
    }

    fun reset(ctx: Context) { p(ctx).edit().remove("on").apply(); FeastDays.chosen = null }
}
