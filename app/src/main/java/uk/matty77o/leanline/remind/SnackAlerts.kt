package uk.matty77o.leanline.remind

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
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.SnackPattern
import java.time.LocalDate

/** Lemy spots when you usually snack and gives you a heads-up 10 minutes before, with a lighter idea of your own. */
object SnackAlerts {
    private const val PREFS = "snack_alerts"
    const val CHANNEL = "lemy_snack_v1"

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("enabled", false) && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
    fun setEnabled(ctx: Context, on0: Boolean) {
        val on = on0 && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
        p(ctx).edit().putBoolean("enabled", on).apply()
        if (on) CoroutineScope(Dispatchers.IO).launch { scheduleNext(ctx) } else cancel(ctx)
    }

    data class Found(val habits: List<SnackPattern.Habit>, val ideas: List<String>)

    suspend fun find(ctx: Context): Found {
        val dao = LeanDb.get(ctx).dao()
        val t = Dates.today()
        val logs = dao.logsRange(t - SnackPattern.WINDOW_DAYS, t - 1)
        val logged = logs.groupBy { it.epochDay }.filterValues { l -> l.sumOf { it.kcal } >= 800 }.keys
        val snacks = logs.filter { it.meal == "SNACKS" }.map { SnackPattern.Snack(it.epochDay, it.minuteOfDay, it.name, it.kcal) }
        return Found(SnackPattern.habits(snacks, logged, t), SnackPattern.lighterIdeas(snacks))
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7300, Intent(ctx, SnackAlertReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    suspend fun scheduleNext(ctx: Context) {
        if (!enabled(ctx)) return
        val f = find(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val next = SnackPattern.nextNudge(f.habits, Dates.today(), Dates.nowMinute())
        val at = if (next == null) System.currentTimeMillis() + 24 * 3_600_000L   // no habits yet: look again tomorrow
        else LocalDate.ofEpochDay(next.first).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + (next.second.minuteOfDay - 10) * 60_000L
        p(ctx).edit().putLong("next_at", at).apply()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun cancel(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))

    fun time(min: Int): String {
        val h = min / 60; val m = min % 60
        val hh = if (h % 12 == 0) 12 else h % 12
        return if (m == 0) "$hh${if (h < 12) "am" else "pm"}" else "$hh:${"%02d".format(m)}${if (h < 12) "am" else "pm"}"
    }

    suspend fun nudge(ctx: Context) {
        val f = find(ctx)
        val now = Dates.nowMinute()
        val habit = f.habits.filter { it.weekend == SnackPattern.isWeekend(Dates.today()) }.minByOrNull { kotlin.math.abs(it.minuteOfDay - now) } ?: return
        // Already had something in the last 45 minutes? Then keep quiet.
        val recent = LeanDb.get(ctx).dao().logsRange(Dates.today(), Dates.today()).any { it.minuteOfDay in (now - 45)..now }
        if (recent) return
        val usual = habit.usual.firstOrNull()
        val idea = f.ideas.firstOrNull { usual == null || !it.startsWith(usual) }
        val text = buildString {
            append("You usually have a snack about ${time(habit.minuteOfDay)}")
            if (usual != null) append(" (often $usual)")
            append(". If you're actually hungry, go lighter")
            append(if (idea != null) ": $idea worked for you before." else ": fruit, a yoghurt or a coffee.")
            append(" Or have a glass of water and see how you feel in 10 minutes.")
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "${uk.matty77o.leanline.lemy.LemyName.value}'s snack heads-up", NotificationManager.IMPORTANCE_HIGH).apply { description = "A nudge just before the time you usually snack" })
        val open = PendingIntent.getActivity(ctx, 7301, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, 7302, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value}: snack o'clock's coming").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
    }
}

class SnackAlertReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!SnackAlerts.enabled(ctx)) return
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == null) runCatching { SnackAlerts.nudge(ctx) }
                // Wait a moment past this habit before looking for the next one.
                kotlinx.coroutines.delay(1000)
                SnackAlerts.scheduleNext(ctx)
            } finally { r.finish() }
        }
    }
}
