package uk.matty77o.leanline.remind

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.track.ensureChannel
import java.util.concurrent.TimeUnit

data class WaterSettings(val targetMl: Int, val remind: Boolean, val startHour: Int, val endHour: Int, val everyHours: Int, val morning: Boolean = true)

object WaterPrefs {
    private const val P = "water"
    fun get(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).let {
        WaterSettings(it.getInt("target", 2000), it.getBoolean("remind", false), it.getInt("start", 9).coerceIn(8, 22), it.getInt("end", 21).coerceIn(9, 23), it.getInt("every", 2), it.getBoolean("morning", true))
    }
    fun save(ctx: Context, s: WaterSettings) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putInt("target", s.targetMl).putBoolean("remind", s.remind)
            .putInt("start", s.startHour).putInt("end", s.endHour).putInt("every", s.everyHours).putBoolean("morning", s.morning).apply()
        schedule(ctx, s.remind || s.morning)
    }
    fun lastNotified(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getLong("last", 0)
    fun markNotified(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putLong("last", System.currentTimeMillis()).apply()
    fun morningSent(ctx: Context, day: Long) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getLong("morning_day", Long.MIN_VALUE) == day
    fun markMorningSent(ctx: Context, day: Long) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putLong("morning_day", day).apply()

    fun schedule(ctx: Context, on: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!on) { wm.cancelUniqueWork("water"); return }
        wm.enqueueUniquePeriodicWork("water", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<WaterWorker>(15, TimeUnit.MINUTES, 5, TimeUnit.MINUTES).build())
    }

    /** Expected intake by now if spread evenly between the reminder hours. */
    fun expectedByNow(s: WaterSettings, minuteOfDay: Int): Int {
        val start = s.startHour * 60; val end = s.endHour * 60
        if (minuteOfDay <= start || end <= start) return 0
        val f = ((minuteOfDay - start).toDouble() / (end - start)).coerceIn(0.0, 1.0)
        return (s.targetMl * f).toInt()
    }
}

/** Nudges only when you're behind pace, inside your hours, and not more often than you chose. */
const val QUIET_START = 23
const val QUIET_END = 8

class WaterWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = WaterPrefs.get(ctx)
        if (!s.remind && !s.morning) return Result.success()
        val now = Dates.nowMinute()
        val today = Dates.today()
        // A dedicated first-thing nudge, independent of the behind-pace calculation.
        // WorkManager is inexact, so allow up to one hour after the chosen start.
        if (s.morning && now in (s.startHour * 60)..(s.startHour * 60 + 60) && !WaterPrefs.morningSent(ctx, today)) {
            if (notify(ctx, 0, s.targetMl, "Good morning — have your first glass of water 💧",
                    "A glass of water is a lovely way to start the day. Tap +250 ml to log it.")) {
                WaterPrefs.markMorningSent(ctx, today)
                WaterPrefs.markNotified(ctx)
            }
        }
        if (!s.remind) return Result.success()
        // Hard quiet hours: never between 23:00 and 08:00, whatever the settings say
        if (now < QUIET_END * 60 || now >= QUIET_START * 60) return Result.success()
        if (now < s.startHour * 60 || now >= s.endHour * 60) return Result.success()
        if (System.currentTimeMillis() - WaterPrefs.lastNotified(ctx) < s.everyHours * 3_600_000L - 5 * 60_000L) return Result.success()
        val day = LeanDb.get(ctx).dao().dayNow(today)
        val drunk = day?.totalWaterMl ?: 0
        val expected = WaterPrefs.expectedByNow(s, now)
        if (drunk >= expected || drunk >= s.targetMl) return Result.success()
        if (notify(ctx, drunk, s.targetMl)) WaterPrefs.markNotified(ctx)
        return Result.success()
    }

    private fun notify(ctx: Context, drunk: Int, target: Int, title: String = "Time for some water", message: String? = null): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = ctx.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel("water")
            if (channel == null || channel.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
        }
        val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val add = PendingIntent.getBroadcast(ctx, 11, Intent(ctx, WaterActionReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "water").setSmallIcon(R.drawable.ic_stat_leanline)
            .setContentTitle(title)
            .setContentText(message ?: String.format(java.util.Locale.UK, "%.1f of %.1f L so far today", drunk / 1000.0, target / 1000.0))
            .setContentIntent(open).setAutoCancel(true).addAction(0, "+250 ml", add).build()
        NotificationManagerCompat.from(ctx).notify(7, n)
        return true
    }
}

/** "+250 ml" button on the reminder. */
class WaterActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                uk.matty77o.leanline.data.WaterRepo.add(LeanDb.get(ctx), Dates.today(), 250, ctx = ctx)
                NotificationManagerCompat.from(ctx).cancel(7)
            } finally { pending.finish() }
        }
    }
}
