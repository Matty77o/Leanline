package uk.matty77o.leanline.glucose

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.GlucoseEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.GlucoseWatch
import uk.matty77o.leanline.setup.AppSetup

/**
 * Reads glucose from CamAPS FX's ongoing notification (it updates with every new sensor reading). Only CamAPS FX
 * notifications are looked at; everything stays on the phone. Readings go into Leanline's glucose log, so charts,
 * meals and the doctor's report all use them, and Lemy warns if sugar is dropping fast.
 */
class CamApsListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!isCamAps(sbn.packageName)) return
        if (AppSetup.source(this) != AppSetup.GlucoseSource.CAMAPS) return
        val ex = sbn.notification.extras
        val reading = GlucoseWatch.parse(ex.getCharSequence("android.title")?.toString(), ex.getCharSequence("android.text")?.toString(),
            ex.getCharSequence("android.subText")?.toString(), ex.getCharSequence("android.bigText")?.toString(), sbn.notification.tickerText?.toString())
            ?: return
        val minute = System.currentTimeMillis() / 60_000L
        scope.launch {
            val dao = LeanDb.get(this@CamApsListener).dao()
            dao.insertGlucose(listOf(GlucoseEntity(epochMs = minute * 60_000L, mmol = reading.mmol, direction = reading.arrow, externalId = "camaps:$minute")))
            lastValue = reading
            checkFalling(this@CamApsListener)
        }
    }

    override fun onDestroy() { super.onDestroy(); scope.coroutineContext[kotlinx.coroutines.Job]?.cancel() }

    companion object {
        @Volatile var lastValue: GlucoseWatch.Reading? = null
        fun isCamAps(pkg: String) = pkg.startsWith("com.camdiab")

        fun accessGranted(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
            return flat.contains(ComponentName(ctx, CamApsListener::class.java).flattenToString())
        }
        fun settingsIntent() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

        /** If sugar is dropping towards a low, Lemy says so (at most every 20 minutes), with your own hypo plan. */
        suspend fun checkFalling(ctx: Context) {
            if (!AppSetup.fallingAlerts(ctx)) return
            val dao = LeanDb.get(ctx).dao()
            val now = System.currentTimeMillis()
            val recent = dao.glucoseSince(now - 30 * 60_000L).map { it.epochMs to it.mmol }
            val t = GlucoseWatch.trend(recent) ?: return
            val today = Dates.today()
            val carbs = dao.logsRange(today - 1, today).filter {
                val ms = java.time.LocalDate.ofEpochDay(it.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + it.minuteOfDay * 60_000L
                now - ms in 0..(2 * 3_600_000L)
            }.sumOf { it.carbs }
            val msg = GlucoseWatch.fallingMessage(t, carbs, AppSetup.hypoPlan(ctx)) ?: return
            val prefs = ctx.getSharedPreferences("glucose_watch", Context.MODE_PRIVATE)
            if (now - prefs.getLong("last_alert", 0) < 20 * 60_000L) return
            prefs.edit().putLong("last_alert", now).apply()
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel("lemy_sugar_v1") == null) nm.createNotificationChannel(
                NotificationChannel("lemy_sugar_v1", "Lemy: sugar dropping", NotificationManager.IMPORTANCE_HIGH).apply { description = "When glucose is falling towards a low" })
            val open = PendingIntent.getActivity(ctx, 7401, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(7402, NotificationCompat.Builder(ctx, "lemy_sugar_v1").setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
                .setContentTitle("Lemy: sugar's dropping").setContentText(msg).setStyle(NotificationCompat.BigTextStyle().bigText(msg))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
