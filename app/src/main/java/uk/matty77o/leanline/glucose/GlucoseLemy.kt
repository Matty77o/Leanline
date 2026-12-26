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
    fun popUp(ctx: Context) = p(ctx).getBoolean("popup", true)
    fun setPopUp(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("popup", on).apply()
    fun canDrawOver(ctx: Context) = android.provider.Settings.canDrawOverlays(ctx)
    private val popKinds = setOf(GlucoseCoach.Kind.LOW, GlucoseCoach.Kind.FALLING, GlucoseCoach.Kind.HIGH_AFTER_MEAL, GlucoseCoach.Kind.HIGH_LONG, GlucoseCoach.Kind.RISING_NO_FOOD)

    /** Lemy over the current app: through his accessibility helper if it's on, else as a see-through window if allowed. */
    private fun showLemy(ctx: Context, a: GlucoseCoach.Advice): Boolean {
        if (!popUp(ctx) || a.kind !in popKinds) return false
        val mood = when (a.kind) { GlucoseCoach.Kind.LOW, GlucoseCoach.Kind.FALLING -> uk.matty77o.leanline.lemy.Mood.WORRIED
            GlucoseCoach.Kind.RISING_NO_FOOD -> uk.matty77o.leanline.lemy.Mood.SURPRISED; else -> uk.matty77o.leanline.lemy.Mood.WORRIED }
        val svc = uk.matty77o.leanline.lemy.LemyService.instance
        if (svc != null) {
            svc.glucoseAlert(uk.matty77o.leanline.lemy.Line(a.title.removePrefix("${uk.matty77o.leanline.lemy.LemyName.value}: ").replaceFirstChar { it.uppercase() } + "\n" + a.text, mood)) {
                ctx.startActivity(Intent(ctx, uk.matty77o.leanline.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return true
        }
        if (canDrawOver(ctx)) return runCatching { ctx.startActivity(GlucoseAlertActivity.intent(ctx, a.title.removePrefix("${uk.matty77o.leanline.lemy.LemyName.value}: ").replaceFirstChar { it.uppercase() }, a.text, mood)) }.isSuccess
        return false
    }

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
                // Name just the last thing eaten (the biggest carbs if several were logged at that time), not a list.
                val last = items.maxWith(compareBy<Pair<uk.matty77o.leanline.data.FoodLogEntity, Long>>({ it.second }, { it.first.carbs })).first
                GlucoseCoach.Meal(last.name.trim(), items.sumOf { it.first.carbs },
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
        // Keep the latest reading handy for the exercise lock and 100-steps alarm (they check it before going off).
        LeanDb.get(ctx).dao().glucoseSince(now - 60 * 60_000L).maxByOrNull { it.epochMs }?.let {
            uk.matty77o.leanline.lemy.LemyPrefs.saveGlucose(ctx, it.mmol, it.epochMs, it.direction) }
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
            if (a.kind.urgent) NotificationChannel(ch, "${uk.matty77o.leanline.lemy.LemyName.value}: sugar dropping or low", NotificationManager.IMPORTANCE_HIGH).apply { description = "When glucose is low or falling towards a low" }
            else NotificationChannel(ch, "${uk.matty77o.leanline.lemy.LemyName.value}: glucose tips", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "${uk.matty77o.leanline.lemy.LemyName.value}'s comments on rises after meals and steady readings" })
        val open = PendingIntent.getActivity(ctx, 7401, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val shown = kotlinx.coroutines.withContext(Dispatchers.Main) { showLemy(ctx, a) }
        val b = NotificationCompat.Builder(ctx, ch).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setColor(0xFFCD781E.toInt()).setContentTitle(a.title).setContentText(a.text).setStyle(NotificationCompat.BigTextStyle().bigText(a.text))
            .setPriority(if (a.kind.urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT).setContentIntent(open).setAutoCancel(true)
        // Lows and drops: if Lemy couldn't pop up over the app, use a full-screen alert (shows over the lock screen too).
        if (a.kind.urgent && !shown && popUp(ctx)) b.setCategory(NotificationCompat.CATEGORY_ALARM).setFullScreenIntent(
            PendingIntent.getActivity(ctx, 7404, GlucoseAlertActivity.intent(ctx, a.title.removePrefix("${uk.matty77o.leanline.lemy.LemyName.value}: "), a.text, uk.matty77o.leanline.lemy.Mood.WORRIED),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE), true)
        nm.notify(if (a.kind.urgent) 7402 else 7403, b.build())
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
