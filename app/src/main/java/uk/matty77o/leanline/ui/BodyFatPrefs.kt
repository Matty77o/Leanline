package uk.matty77o.leanline.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Whether your body-fat % comes from a proper measurement (DEXA, Bod Pod or callipers by a trained person).
 * Bathroom and smart scales guess body fat from a weak electrical current and can be out by 5% or more,
 * so their readings are never used for calories: this stays off unless you turn it on.
 */
object BodyFatPrefs {
    private const val PREFS = "body_fat"
    @Volatile var measured: Boolean = false
        private set
    /** Bumped when the setting changes, so targets recalculate straight away. */
    val version = MutableStateFlow(0)

    fun load(ctx: Context) { measured = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("measured", false) }

    fun set(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("measured", on).apply()
        measured = on; version.value++
    }
}
