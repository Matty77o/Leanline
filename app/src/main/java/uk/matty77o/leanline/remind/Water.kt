package uk.matty77o.leanline.remind

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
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
import java.time.ZonedDateTime

data class WaterSettings(val targetMl: Int, val remind: Boolean, val startHour: Int, val endHour: Int, val everyHours: Int, val morning: Boolean = true)

object WaterPrefs {
    private const val P = "water"
    fun get(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).let {
        WaterSettings(it.getInt("target", 2000), it.getBoolean("remind", false), it.getInt("start", 9).coerceIn(8, 22), it.getInt("end", 21).coerceIn(9, 23), it.getInt("every", 2), it.getBoolean("morning", true))
    }
    fun save(ctx: Context, s: WaterSettings) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putInt("target", s.targetMl).putBoolean("remind", s.remind)
            .putInt("start", s.startHour).putInt("end", s.endHour).putInt("every", s.everyHours).putBoolean("morning", s.morning).apply()
        schedule(ctx, s.remind)
        scheduleMorning(ctx, s.morning, s.startHour)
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

    fun scheduleMorning(ctx: Context, enabled: Boolean, hour: Int, forceTomorrow: Boolean = false) {
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        val intent = Intent(ctx, MorningWaterReceiver::class.java).setAction(MorningWaterReceiver.ACTION)
        val pending = PendingIntent.getBroadcast(ctx, 9071, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!enabled) {
            alarm.cancel(pending)
            pending.cancel()
            return
        }
        val now = ZonedDateTime.now(Dates.zone)
        val target = if (forceTomorrow) now.toLocalDate().plusDays(1).atTime(hour.coerceIn(QUIET_END, QUIET_START - 1), 0).atZone(now.zone) else nextMorningTrigger(now, hour)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.toInstant().toEpochMilli(), pending)
    }

    internal fun scheduleMorningAt(ctx: Context, atMillis: Long) {
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        val intent = Intent(ctx, MorningWaterReceiver::class.java).setAction(MorningWaterReceiver.ACTION)
        val pending = PendingIntent.getBroadcast(ctx, 9071, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
    }

    internal fun nextMorningTrigger(now: ZonedDateTime, hour: Int): ZonedDateTime {
        val target = now.toLocalDate().atTime(hour.coerceIn(QUIET_END, QUIET_START - 1), 0).atZone(now.zone)
        return when {
            now.isBefore(target) -> target
            !now.isAfter(target.plusMinutes(60)) -> now.plusSeconds(5)
            else -> target.plusDays(1)
        }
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


/** Render the water-glass vector as the notification's large image. */
private fun waterGlassIcon(ctx: Context): Bitmap {
    val drawable = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_water_glass)!!
    val size = (64 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(Canvas(bitmap))
    return bitmap
}

class WaterWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = WaterPrefs.get(ctx)
        if (!s.remind) return Result.success()
        // Feast days are a day off: no reminders at all.
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.feastNow()) return Result.success()
        val now = Dates.nowMinute()
        // Hard quiet hours: never between 23:00 and 08:00, whatever the settings say
        if (now < QUIET_END * 60 || now >= QUIET_START * 60) return Result.success()
        if (now < s.startHour * 60 || now >= s.endHour * 60) return Result.success()
        if (System.currentTimeMillis() - WaterPrefs.lastNotified(ctx) < s.everyHours * 3_600_000L - 5 * 60_000L) return Result.success()
        val day = LeanDb.get(ctx).dao().dayNow(Dates.today())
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
            val channel = ctx.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel("water_v10")
            if (channel == null || channel.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
        }
        val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val add = PendingIntent.getBroadcast(ctx, 11, Intent(ctx, WaterActionReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "water_v10").setSmallIcon(R.drawable.ic_stat_water)
            .setLargeIcon(waterGlassIcon(ctx))
            .setContentTitle(title)
            .setContentText(message ?: "${uk.matty77o.leanline.engine.Fluid.label(drunk)} of ${uk.matty77o.leanline.engine.Fluid.label(target)} so far today")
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
                NotificationManagerCompat.from(ctx).cancel(9071)
            } finally { pending.finish() }
        }
    }
}


/** Separate daily alarm so the morning nudge is not dependent on periodic WorkManager timing. */
class MorningWaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val settings = WaterPrefs.get(ctx)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
            WaterPrefs.schedule(ctx, settings.remind)
            WaterPrefs.scheduleMorning(ctx, settings.morning, settings.startHour)
            return
        }
        if (intent.action != ACTION) return
        if (!settings.morning) return
        val now = Dates.nowMinute()
        val end = settings.startHour * 60 + 60
        val today = Dates.today()
        if (now in (settings.startHour * 60)..end && !WaterPrefs.morningSent(ctx, today)) {
            if (WaterNotifications.sendMorning(ctx)) {
                WaterPrefs.markMorningSent(ctx, today)
            } else if (now < end) {
                WaterPrefs.scheduleMorningAt(ctx, System.currentTimeMillis() + 10 * 60_000L)
                return
            }
        }
        WaterPrefs.scheduleMorning(ctx, true, settings.startHour, forceTomorrow = true)
    }

    companion object {
        const val ACTION = "uk.matty77o.leanline.ACTION_MORNING_WATER"
    }
}

object WaterNotifications {
    fun sendMorning(ctx: Context): Boolean = post(
        ctx,
        "Good morning — have your first glass of water 💧",
        "A glass of water is a lovely way to start the day. Tap +250 ml to log it.",
        9071
    )

    fun sendTest(ctx: Context): Boolean = post(
        ctx,
        "Leanline water reminder test",
        "Notifications are working. Your morning water nudge is set.",
        9072
    )

    private fun post(ctx: Context, title: String, message: String, id: Int): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = ctx.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel("water_v10")
            if (channel == null || channel.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
        }
        val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val add = PendingIntent.getBroadcast(ctx, 11, Intent(ctx, WaterActionReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(ctx, "water_v10")
            .setSmallIcon(R.drawable.ic_stat_water)
            .setLargeIcon(waterGlassIcon(ctx))
            .setContentTitle(title).setContentText(message)
            .setContentIntent(open).setAutoCancel(true).addAction(0, "+250 ml", add).build()
        NotificationManagerCompat.from(ctx).notify(id, notification)
        return true
    }
}
