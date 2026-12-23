package uk.matty77o.leanline.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Other fitness or workout apps to block for the 48 hours after a seizure: opening one sends you back to the home
 * screen (through Lemy's accessibility service), and its notifications and reminders are cleared (through the
 * notification access Leanline uses for CamAPS FX). Nothing is blocked outside the pause.
 */
object SeizureAppBlock {
    private const val PREFS = "seizure_app_block"
    data class App(val pkg: String, val label: String)

    /** Words that suggest a workout or fitness app, so they're ticked to start with. */
    private val FITNESS = Regex("lose weight|weight loss|workout|fitness|exercise|gym|\\babs\\b|six pack|yoga|pilates|hiit|running|run tracker|strava|couch to 5k|c25k|step counter|pedometer|30 day", RegexOption.IGNORE_CASE)

    fun installedApps(ctx: Context): List<App> {
        val pm = ctx.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
            .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }

    fun looksLikeFitness(a: App) = FITNESS.containsMatchIn(a.label) || FITNESS.containsMatchIn(a.pkg.replace('.', ' '))

    /** The chosen apps. Before anything is chosen, every installed app that looks like a workout app. */
    fun blocked(ctx: Context): Set<String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getStringSet("apps", null) ?: installedApps(ctx).filter(::looksLikeFitness).map { it.pkg }.toSet().also { set(ctx, it) }
    }

    fun set(ctx: Context, apps: Set<String>) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("apps", apps).apply()

    // Who it's for. Epilepsy is the parent: its list covers seizures, breaks and low sugar. Without epilepsy, people
    // with diabetes get their own "block workout apps when my sugar is low" switch, using the same list.
    fun epilepsy(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("epilepsy", false)
    fun diabetes(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("diabetes", false)
    fun hypoOn(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("hypo_on", true)
    fun setHypoOn(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("hypo_on", on).apply()
    /** Kept in step with the health profile so Lemy's service (which can't read the database quickly) knows. */
    fun syncConditions(ctx: Context, epilepsy: Boolean, diabetes: Boolean) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("epilepsy", epilepsy).putBoolean("diabetes", diabetes).apply()

    /** True when this app should be blocked right now. */
    fun shouldBlock(ctx: Context, pkg: String): Boolean {
        if (pkg !in blocked(ctx)) return false
        // A seizure pause that's running is always honoured, even if the condition was removed since.
        if (SeizureSafetyPrefs.restrictionEndMs(ctx) > System.currentTimeMillis()) return true
        return when {
            epilepsy(ctx) -> ExerciseGate.blocked(ctx)
            diabetes(ctx) && hypoOn(ctx) -> HypoLock.active(ctx)
            else -> false
        }
    }
}
