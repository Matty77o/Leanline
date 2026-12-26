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

    override fun onListenerConnected() {
        super.onListenerConnected(); instance = this
        clearBlocked()
        CamApsStatus.connected(this, true)
        // Pick up CamAPS FX's notification straight away if it's already showing.
        runCatching { activeNotifications?.filter { isCamAps(it.packageName) }?.forEach { handle(it) } }
        CamApsStatus.setActive(this, runCatching { activeNotifications?.any { isCamAps(it.packageName) } }.getOrNull())
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected(); instance = null
        CamApsStatus.connected(this, false)
        runCatching { requestRebind(ComponentName(this, CamApsListener::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // After a seizure: clear notifications and reminders from the workout apps you've chosen to block.
        if (runCatching { uk.matty77o.leanline.data.SeizureAppBlock.shouldBlock(this, sbn.packageName) }.getOrDefault(false)) {
            runCatching { cancelNotification(sbn.key) }; return
        }
        if (isCamAps(sbn.packageName)) handle(sbn)
    }

    /** Clears notifications already showing from apps blocked after a seizure. */
    fun clearBlocked() {
        runCatching { activeNotifications?.filter { uk.matty77o.leanline.data.SeizureAppBlock.shouldBlock(this, it.packageName) }?.forEach { cancelNotification(it.key) } }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (!isCamAps(sbn.packageName)) return
        CamApsStatus.setActive(this, runCatching { activeNotifications?.any { isCamAps(it.packageName) } }.getOrNull() ?: false)
    }

    private fun handle(sbn: StatusBarNotification) {
        CamApsStatus.seen(this)
        CamApsStatus.setActive(this, true)
        if (AppSetup.source(this) != AppSetup.GlucoseSource.CAMAPS) return
        val ex = sbn.notification.extras
        val parts = arrayOf(ex.getCharSequence("android.title")?.toString(), ex.getCharSequence("android.text")?.toString(),
            ex.getCharSequence("android.subText")?.toString(), ex.getCharSequence("android.bigText")?.toString(), sbn.notification.tickerText?.toString())
        // CamAPS FX draws its own layout (big number, "mmol/L", arrow picture), so the standard fields are often empty.
        // Read the text inside its layout too, the way xDrip+ does.
        val inside = if (GlucoseWatch.parse(*parts) == null) layoutTexts(sbn.notification) else emptyList()
        val reading = GlucoseWatch.parse(*parts) ?: GlucoseWatch.parse(inside.joinToString(" "))
        if (reading == null) { CamApsStatus.unreadable(this, (parts.filterNotNull().filter { it.isNotBlank() } + inside).joinToString(" · ").take(160)); return }
        CamApsStatus.parsed(this)
        val minute = System.currentTimeMillis() / 60_000L
        scope.launch {
            val dao = LeanDb.get(this@CamApsListener).dao()
            dao.insertGlucose(listOf(GlucoseEntity(epochMs = minute * 60_000L, mmol = reading.mmol, direction = reading.arrow ?: derivedArrow(dao, reading.mmol), externalId = "camaps:$minute")))
            lastValue = reading
            GlucoseLemy.react(this@CamApsListener)
            uk.matty77o.leanline.widget.LeanlineWidgetProvider.refresh(this@CamApsListener)
        }
    }

    /** Every bit of text (and image description) in the notification's own layouts. */
    @Suppress("DEPRECATION")
    private fun layoutTexts(n: android.app.Notification): List<String> {
        val out = LinkedHashSet<String>()
        fun walk(v: android.view.View) {
            if (v is android.widget.TextView) v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            v.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        val views = mutableListOf(n.contentView, n.bigContentView, n.headsUpContentView)
        if (views.all { it == null }) runCatching { android.app.Notification.Builder.recoverBuilder(this, n).let { b -> views += b.createContentView(); views += b.createBigContentView() } }
        val parent = android.widget.FrameLayout(this)
        views.filterNotNull().forEach { rv -> runCatching { walk(rv.apply(this, parent)) } }
        return out.toList()
    }

    /** CamAPS FX shows its arrow as a picture, so when there's no arrow in the text, work it out from the last 15 minutes. */
    private suspend fun derivedArrow(dao: uk.matty77o.leanline.data.LeanDao, mmol: Double): String? {
        val now = System.currentTimeMillis()
        val pts = dao.glucoseSince(now - 20 * 60_000L).map { it.epochMs to it.mmol } + (now to mmol)
        val t = GlucoseWatch.trend(pts) ?: return null
        return when { t.perMin >= 0.14 -> "DoubleUp"; t.perMin >= 0.085 -> "SingleUp"; t.perMin >= 0.04 -> "FortyFiveUp"
            t.perMin <= -0.14 -> "DoubleDown"; t.perMin <= -0.085 -> "SingleDown"; t.perMin <= -0.04 -> "FortyFiveDown"; else -> "Flat" }
    }

    override fun onDestroy() { super.onDestroy(); scope.coroutineContext[kotlinx.coroutines.Job]?.cancel() }

    companion object {
        @Volatile var lastValue: GlucoseWatch.Reading? = null
        @Volatile var instance: CamApsListener? = null

        /** Ask the running listener to look again (or Android to restart it). */
        fun recheck(ctx: Context) {
            val i = instance
            if (i != null) runCatching { i.activeNotifications?.filter { isCamAps(it.packageName) }?.also { l -> CamApsStatus.setActive(ctx, l.isNotEmpty()) }?.forEach { i.handle(it) } }
            else runCatching { requestRebind(ComponentName(ctx, CamApsListener::class.java)) }
        }
        fun isCamAps(pkg: String) = pkg.startsWith("com.camdiab")

        fun accessGranted(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
            return flat.contains(ComponentName(ctx, CamApsListener::class.java).flattenToString())
        }
        fun settingsIntent() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

        /** If sugar is dropping towards a low, Lemy says so (at most every 20 minutes), with your own hypo plan. */
        suspend fun checkFalling(ctx: Context) = GlucoseLemy.react(ctx)

        @Suppress("unused") private suspend fun oldCheckFalling(ctx: Context) {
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
                NotificationChannel("lemy_sugar_v1", "${uk.matty77o.leanline.lemy.LemyName.value}: sugar dropping", NotificationManager.IMPORTANCE_HIGH).apply { description = "When glucose is falling towards a low" })
            val open = PendingIntent.getActivity(ctx, 7401, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(7402, NotificationCompat.Builder(ctx, "lemy_sugar_v1").setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
                .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value}: sugar's dropping").setContentText(msg).setStyle(NotificationCompat.BigTextStyle().bigText(msg))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
