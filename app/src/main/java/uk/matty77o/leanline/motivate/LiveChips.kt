package uk.matty77o.leanline.motivate

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb

/**
 * Android 16 Live Updates for timers: a small chip in the status bar (and Samsung's Now Bar) with a clock that runs
 * by itself. Used for the fast between eating windows (opt-in) and the lock's emergency time-out.
 */
object LiveChips {
    private const val CHANNEL = "live_chips"
    private const val FAST_ID = 4301
    private const val EMERGENCY_ID = 4302

    private fun channel(ctx: Context): String {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Live timers", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Fasting and lock timers shown in the status bar"; setShowBadge(false)
            })
        return CHANNEL
    }

    private fun live(short: String) = Bundle().apply {
        putBoolean("android.requestPromotedOngoing", true)
        putString("android.shortCriticalText", short)
    }

    private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 4300, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    // ---------------- Fasting ----------------
    fun fastOn(ctx: Context) = ctx.getSharedPreferences("live_chips", Context.MODE_PRIVATE).getBoolean("fast", false)
    fun setFastOn(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("live_chips", Context.MODE_PRIVATE).edit().putBoolean("fast", on).apply()
        updateFast(ctx)
    }

    /** Shows the fast (time since your last food, and when the window opens) or clears it, then sets the next check. */
    fun updateFast(ctx: Context) {
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val nm = app.getSystemService(NotificationManager::class.java)
            val profile = runCatching { LeanDb.get(app).dao().profileNow() }.getOrNull()
            val hp = profile?.healthProfile()
            val hours = hp?.mealTiming?.windowHours
            // Never for under-18s or eating-disorder history, and only when turned on.
            if (!fastOn(app) || hp == null || hours == null || uk.matty77o.leanline.engine.Safeguards.on(app)) { nm.cancel(FAST_ID); return@launch }
            val now = System.currentTimeMillis()
            val last = runCatching { LeanDb.get(app).dao().lastLog() }.getOrNull()?.let {
                java.time.LocalDate.ofEpochDay(it.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + it.minuteOfDay * 60_000L }
            val s = uk.matty77o.leanline.engine.FastingTimer.state(now, last, hp.eatingWindowStart, hours, Dates.zone)
            if (s.eatingNow) nm.cancel(FAST_ID) else {
                val since = last?.takeIf { it <= now } ?: (now - (s.targetFastMin - s.nextChangeMin) * 60_000L)
                val n = NotificationCompat.Builder(app, channel(app)).setSmallIcon(R.drawable.ic_stat_leanline)
                    .setContentTitle("Fasting").setContentText("Window opens at ${Dates.time(s.windowStart)}. Water, black tea and coffee are fine.")
                    .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setContentIntent(open(app))
                    .setWhen(since).setUsesChronometer(true).setShowWhen(true)
                    .setCategory("progress").addExtras(live("Fast")).build()
                runCatching { nm.notify(FAST_ID, n) }
            }
            // Check again when the window next opens or closes.
            val at = now + s.nextChangeMin * 60_000L + 30_000L
            val pi = PendingIntent.getBroadcast(app, 4301, Intent(app, LiveChipReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            app.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, pi)
        }
    }

    // ---------------- Lock emergency time-out ----------------
    /** While the exercise lock is stepped aside for an emergency or a call: a chip counting down to when it can come back. */
    fun emergency(ctx: Context, untilMs: Long) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val left = untilMs - System.currentTimeMillis()
        if (left <= 0) { nm.cancel(EMERGENCY_ID); return }
        val n = NotificationCompat.Builder(ctx, channel(ctx)).setSmallIcon(R.drawable.ic_stat_leanline)
            .setContentTitle("Lemy's lock is stepped aside").setContentText("For your call or emergency. It won't come back before the time's up.")
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setContentIntent(open(ctx))
            .setWhen(untilMs).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
            .setTimeoutAfter(left).setCategory("progress").addExtras(live("${(left / 60_000L) + 1} min")).build()
        runCatching { nm.notify(EMERGENCY_ID, n) }
    }
}

/** Wakes at the start and end of the eating window to show or clear the fasting chip. */
class LiveChipReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { LiveChips.updateFast(context) }
}
