package uk.matty77o.leanline

import android.content.Context

/**
 * Crash reports through Firebase Crashlytics: what went wrong in the code, the phone model and Android version.
 * Nothing you log is included. On unless switched off in Me → Backup and data. Does nothing in builds without
 * Firebase set up.
 */
object CrashReports {
    private fun p(ctx: Context) = ctx.getSharedPreferences("crash_reports", Context.MODE_PRIVATE)
    fun available(ctx: Context) = runCatching { com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)
    fun enabled(ctx: Context) = p(ctx).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("on", on).apply(); apply(ctx) }
    fun apply(ctx: Context) {
        if (!available(ctx)) return
        runCatching { com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = enabled(ctx) }
    }
}
