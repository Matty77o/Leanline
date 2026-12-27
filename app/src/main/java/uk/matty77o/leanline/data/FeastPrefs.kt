package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.FeastDays

/** Which feast days count on this phone. Until someone changes it, it's the defaults for the phone's region. */
object FeastPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("feast_days", Context.MODE_PRIVATE)

    fun region(): String = java.util.Locale.getDefault().country.ifBlank { "GB" }

    fun chosen(ctx: Context): Set<String>? = p(ctx).getStringSet("on", null)?.toSet()

    fun faith(ctx: Context): FeastDays.Faith = runCatching { FeastDays.Faith.valueOf(p(ctx).getString("faith", "")!!) }.getOrDefault(FeastDays.Faith.NOT_SAID)
    fun faithSet(ctx: Context) = p(ctx).contains("faith")
    /** Choosing a religion sets the feast days to match (and clears any hand-picked ones). */
    fun setFaith(ctx: Context, f: FeastDays.Faith) { p(ctx).edit().putString("faith", f.name).remove("on").apply(); apply(ctx) }
    fun preset(ctx: Context) = FeastDays.preset(region(), faith(ctx))

    /** Loads the choice into the engine. Hand-picked feast days are a Plus feature; otherwise it's the preset. */
    fun apply(ctx: Context) {
        FeastDays.chosen = if (uk.matty77o.leanline.plus.Plus.active.value) chosen(ctx) ?: preset(ctx) else preset(ctx)
        FeastDays.recoveryOn = recoveryOn(ctx)
    }
    fun recoveryOn(ctx: Context) = p(ctx).getBoolean("recovery", true)
    fun setRecoveryOn(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("recovery", on).apply(); FeastDays.recoveryOn = on }

    fun set(ctx: Context, id: String, on: Boolean) {
        if (!uk.matty77o.leanline.plus.Plus.active.value) return
        val now = (chosen(ctx) ?: preset(ctx)).let { if (on) it + id else it - id }
        p(ctx).edit().putStringSet("on", now).apply()
        FeastDays.chosen = now
    }

    /** Today's holiday recovery ("day 3 of 9"), saved by the app so the alarm and lock can follow it. */
    fun setRecovery(ctx: Context, day: Long, label: String?) =
        p(ctx).edit().putLong("rec_day", day).putString("rec_label", label).apply()
    fun recovery(ctx: Context, day: Long): String? =
        if (p(ctx).getLong("rec_day", -1L) == day) p(ctx).getString("rec_label", null) else null

    fun reset(ctx: Context) { p(ctx).edit().remove("on").apply(); apply(ctx) }
}
