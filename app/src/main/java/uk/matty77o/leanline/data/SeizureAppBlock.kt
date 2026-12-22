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

    /** True when this app should be blocked right now. */
    fun shouldBlock(ctx: Context, pkg: String): Boolean = SeizureSafetyPrefs.isRestricted(ctx) && pkg in blocked(ctx)
}
