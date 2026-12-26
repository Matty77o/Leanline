package uk.matty77o.leanline.lock

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import uk.matty77o.leanline.data.Dates
import java.time.LocalDate

/**
 * C-section recovery: while it's on, the exercise lock and workouts use gentle, low-impact moves only (no jumping,
 * twisting, crunches or anything overhead or stretching the tummy). It lasts 6 months at a time; when that's up,
 * Lemy asks whether to keep it for another 6 months or turn it off, and asks again each day until you choose.
 * Kept on this phone only. General guidance, not medical advice: your GP, midwife or physio know your recovery best.
 */
object CSection {
    const val MONTHS = 6L
    private fun p(ctx: Context) = ctx.getSharedPreferences("csection", Context.MODE_PRIVATE)
    fun on(ctx: Context) = p(ctx).getBoolean("on", false)
    /** The day the current 6 months ends. */
    fun until(ctx: Context): Long? = p(ctx).getLong("until", -1).takeIf { on(ctx) && it > 0 }
    fun due(ctx: Context) = until(ctx)?.let { Dates.today() >= it } ?: false

    fun turnOn(ctx: Context) { p(ctx).edit().putBoolean("on", true).putLong("until", LocalDate.ofEpochDay(Dates.today()).plusMonths(MONTHS).toEpochDay()).apply(); schedule(ctx) }
    fun extend(ctx: Context) {
        val from = maxOf(Dates.today(), until(ctx) ?: Dates.today())
        p(ctx).edit().putBoolean("on", true).putLong("until", LocalDate.ofEpochDay(from).plusMonths(MONTHS).toEpochDay()).apply()
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID); schedule(ctx)
    }
    fun turnOff(ctx: Context) {
        p(ctx).edit().putBoolean("on", false).remove("until").apply()
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID); schedule(ctx)
    }

    private const val NOTE_ID = 7901
    private fun pending(ctx: Context, action: String? = null, code: Int = 7900) = PendingIntent.getBroadcast(ctx, code,
        Intent(ctx, CSectionReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Alarm for 10am on the day the 6 months is up (or tomorrow at 10am if it's already up and not answered). */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val u = until(ctx) ?: run { am.cancel(pending(ctx)); return }
        val day = maxOf(u, if (Dates.nowMinute() >= 10 * 60) Dates.today() + 1 else Dates.today())
        val at = LocalDate.ofEpochDay(day).atTime(10, 0).atZone(Dates.zone).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun remind(ctx: Context) {
        if (!due(ctx) || uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("csection_v1") == null) nm.createNotificationChannel(
            NotificationChannel("csection_v1", "C-section recovery", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Every 6 months: keep the gentle exercises or turn them off" })
        val text = "It's been 6 months with gentle exercises for your C-section recovery. Keep them for another 6 months, or turn them off if you're ready (check with your GP, midwife or physio if you're unsure)."
        val open = PendingIntent.getActivity(ctx, 7902, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(NOTE_ID, NotificationCompat.Builder(ctx, "csection_v1").setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy).setColor(0xFFCD781E.toInt())
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value}: still recovering from your C-section?").setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(0, "Keep 6 more months", pending(ctx, ACTION_EXTEND, 7903)).addAction(0, "Turn off", pending(ctx, ACTION_OFF, 7904))
            .setContentIntent(open).setAutoCancel(false).build())
    }

    const val ACTION_EXTEND = "uk.matty77o.leanline.CSECTION_EXTEND"
    const val ACTION_OFF = "uk.matty77o.leanline.CSECTION_OFF"
}

class CSectionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            CSection.ACTION_EXTEND -> CSection.extend(ctx)
            CSection.ACTION_OFF -> CSection.turnOff(ctx)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> CSection.schedule(ctx)
            else -> { CSection.remind(ctx); CSection.schedule(ctx) }
        }
    }
}
