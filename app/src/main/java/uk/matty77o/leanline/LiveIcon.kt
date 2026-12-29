package uk.matty77o.leanline

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The app icon's ring fills up with today's calories, in quarter steps, and turns orange when you go over.
 * Android can only swap between icons the app ships with, so it switches launcher aliases. It only switches when
 * you leave the app, so nothing changes while you're using it.
 */
object LiveIcon {
    val STATES = listOf("p0", "p25", "p50", "p75", "p100", "over")
    private const val PREFS = "live_icon"

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", true)
    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", on).apply()
        update(ctx)
    }

    /** Which icon fits: nearest quarter of today's target, or "over" once you're past it. */
    fun stateFor(eaten: Double, target: Double): String {
        if (target <= 0) return "p0"
        val f = eaten / target
        return when {
            f > 1.02 -> "over"
            f >= 0.875 -> "p100"
            f >= 0.625 -> "p75"
            f >= 0.375 -> "p50"
            f >= 0.125 -> "p25"
            else -> "p0"
        }
    }

    /** Applies the right icon for today's numbers (saved by the app as you log). */
    fun update(ctx: Context) {
        val snap = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE)
        val today = uk.matty77o.leanline.data.Dates.today()
        val want = if (!enabled(ctx)) "p0" else if (snap.getLong("day", -1) != today) "p0"
            else snap.getFloat("focus_eaten", -1f).takeIf { it >= 0 && snap.getFloat("focus_target", 0f) > 0 }
                ?.let { stateFor(it.toDouble(), snap.getFloat("focus_target", 0f).toDouble()) }
                ?: stateFor(snap.getFloat("kcal_eaten", 0f).toDouble(), snap.getFloat("kcal_target", 0f).toDouble())
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("current", "p0") == want && prefs.getBoolean("applied", false)) return
        val pm = ctx.packageManager
        // Turn the new one on before the old one off, so there's always a launcher icon.
        runCatching {
            pm.setComponentEnabledSetting(ComponentName(ctx, "${ctx.packageName}.Launcher_$want"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            STATES.filter { it != want }.forEach { s ->
                pm.setComponentEnabledSetting(ComponentName(ctx, "${ctx.packageName}.Launcher_$s"),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
            prefs.edit().putString("current", want).putBoolean("applied", true).apply()
            // The long-press shortcuts belong to the icon that's showing, so move them with it.
            Shortcuts.publish(ctx)
        }
        uk.matty77o.leanline.lemy.HomeLemy.refresh(ctx)
    }
}
