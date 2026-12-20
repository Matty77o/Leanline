package uk.matty77o.leanline.glucose

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.GlucoseCoach
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.setup.AppSetup
import java.time.LocalDate

/** Lemy reacting to glucose (CamAPS FX or Nightscout): the reading, its arrow and what was eaten. Never treatment advice. */
object GlucoseLemy {
    private fun p(ctx: Context) = ctx.getSharedPreferences("glucose_watch", Context.MODE_PRIVATE)
    fun tipsOn(ctx: Context) = p(ctx).getBoolean("tips", true)
    fun setTipsOn(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("tips", on).apply()
    fun followNs(ctx: Context) = p(ctx).getBoolean("follow_ns", true)
    fun setFollowNs(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("follow_ns", on).apply(); scheduleNs(ctx) }

    /** Meals with carbs in the last 4 hours, grouped by meal. */
    suspend fun recentMeals(ctx: Context, nowMs: Long): List<GlucoseCoach.Meal> {
        val today = Dates.today()
        val logs = LeanDb.get(ctx).dao().logsRange(today - 1, today)
        return logs.map { l -> l to (LocalDate.ofEpochDay(l.epochDay).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + l.minuteOfDay * 60_000L) }
            .filter { (_, ms) -> nowMs - ms in 0..(4 * 3_600_000L) }
            .groupBy { (l, _) -> l.epochDay to l.meal }
            .map { (k, items) ->
                val names = items.sortedByDescending { it.first.carbs }.map { it.first.name.trim() }.distinct()
                GlucoseCoach.Meal(names.take(2).joinToString(" and ") + if (names.size > 2) " and more" else "", items.sumOf { it.first.carbs },
                    ((nowMs - items.maxOf { it.second }) / 60_000L).toInt(), k.second.lowercase().replaceFirstChar { it.uppercase() })
            }
    }

    suspend fun advice(ctx: Context, nowMs: Long = System.currentTimeMillis()): GlucoseCoach.Advice? = withContext(Dispatchers.IO) {
        val dao = LeanDb.get(ctx).dao()
        val rs = dao.glucoseSince(nowMs - 3 * 3_600_000L)
        val latest = rs.maxByOrNull { it.epochMs } ?: return@withContext null
        GlucoseCoach.assess(rs.map { it.epochMs to it.mmol }, latest.direction, recentMeals(ctx, nowMs), AppSetup.hypoPlan(ctx), nowMs)
    }

    /** After each new reading: tell the person if there's something worth saying (with cooldowns so it never nags). */
    suspend fun react(ctx: Context) {
        val now = System.currentTimeMillis()
        val a = advice(ctx, now) ?: return
        if (!a.kind.notify) return
        if (a.kind.urgent && !AppSetup.fallingAlerts(ctx)) return
        if (!a.kind.urgent && !tipsOn(ctx)) return
        val prefs = p(ctx)
        val key = "last_" + a.kind.name
        if (now - prefs.getLong(key, 0) < a.kind.cooldownMin * 60_000L) return
        if (a.kind == GlucoseCoach.Kind.STEADY_AFTER_MEAL && prefs.getLong("praise_day", -1) == Dates.today()) return
        prefs.edit().putLong(key, now).apply { if (a.kind == GlucoseCoach.Kind.STEADY_AFTER_MEAL) putLong("praise_day", Dates.today()) }.apply()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = if (a.kind.urgent) "lemy_sugar_v1" else "lemy_sugar_tips_v1"
        if (nm.getNotificationChannel(ch) == null) nm.createNotificationChannel(
            if (a.kind.urgent) NotificationChannel(ch, "Lemy: sugar dropping or low", NotificationManager.IMPORTANCE_HIGH).apply { description = "When glucose is low or falling towards a low" }
            else NotificationChannel(ch, "Lemy: glucose tips", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Lemy's comments on rises after meals and steady readings" })
        val open = PendingIntent.getActivity(ctx, 7401, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(if (a.kind.urgent) 7402 else 7403, NotificationCompat.Builder(ctx, ch).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setColor(0xFFCD781E.toInt()).setContentTitle(a.title).setContentText(a.text).setStyle(NotificationCompat.BigTextStyle().bigText(a.text))
            .setPriority(if (a.kind.urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT).setContentIntent(open).setAutoCancel(true).build())
    }

    // ---------- Nightscout in the background ----------
    private fun nsPending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7420, Intent(ctx, NightscoutFollowReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Checks Nightscout about every 5 minutes (one small download) so Lemy can react while the app is closed. */
    fun scheduleNs(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!followNs(ctx) || Nightscout.config(ctx) == null || AppSetup.source(ctx) == AppSetup.GlucoseSource.CAMAPS) { am.cancel(nsPending(ctx)); return }
        val at = System.currentTimeMillis() + 5 * 60_000L
        if (uk.matty77o.leanline.move.MoveReminder.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, nsPending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, nsPending(ctx))
    }

    fun nsLast(ctx: Context) = ctx.getSharedPreferences("nightscout", Context.MODE_PRIVATE).getLong("last", 0)
    fun nsError(ctx: Context) = ctx.getSharedPreferences("nightscout", Context.MODE_PRIVATE).getString("error", null)
}

class NightscoutFollowReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && Nightscout.config(ctx) != null) {
                    Nightscout.sync(ctx, LeanDb.get(ctx).dao())
                    GlucoseLemy.react(ctx)
                }
            } finally { GlucoseLemy.scheduleNs(ctx); r.finish() }
        }
    }
}
