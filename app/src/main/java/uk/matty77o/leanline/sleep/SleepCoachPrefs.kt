package uk.matty77o.leanline.sleep

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.SleepCoach
import java.time.LocalDate

/** Sleep coach plan, kept on the phone, with a wind-down nudge and a bedtime reminder each evening. */
object SleepCoachPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("sleep_coach", Context.MODE_PRIVATE)
    const val CHANNEL = "sleep_coach_v1"

    fun plan(ctx: Context): SleepCoach.Plan? = p(ctx).takeIf { it.getBoolean("on", false) }?.let {
        SleepCoach.Plan(it.getInt("sb", 0), it.getInt("sw", 0), it.getInt("gb", 0), it.getInt("gw", 0), it.getInt("b", 0), it.getInt("w", 0), it.getLong("day", 0))
    }
    fun save(ctx: Context, pl: SleepCoach.Plan?) {
        if (pl == null) { p(ctx).edit().putBoolean("on", false).apply(); cancel(ctx); return }
        p(ctx).edit().putBoolean("on", true).putInt("sb", pl.startBed).putInt("sw", pl.startWake).putInt("gb", pl.goalBed).putInt("gw", pl.goalWake)
            .putInt("b", pl.bed).putInt("w", pl.wake).putLong("day", pl.lastStepDay).apply()
        schedule(ctx)
        uk.matty77o.leanline.remind.LemyTipsReminder.schedule(ctx)   // the bedtime tip follows the plan
    }

    /** Moves the plan on for this evening, holding if last night's detected bedtime was 30+ minutes late. */
    suspend fun refresh(ctx: Context): SleepCoach.Plan? {
        val pl = plan(ctx) ?: return null
        val today = Dates.today()
        if (today <= pl.lastStepDay) return pl
        val last = LeanDb.get(ctx).dao().daysRange(today, today).firstOrNull()?.bedtimeMin   // bedtime belonging to last night
        // Stored as minutes from the start of the previous day (23:30 = 1410, 01:30 = 1530), the same night clock the plan uses.
        val next = SleepCoach.advance(pl, today, last?.let { if (it >= 720) it else SleepCoach.bedClock(it) })
        save(ctx, next)
        return next
    }

    private fun pending(ctx: Context, kind: String, code: Int) = PendingIntent.getBroadcast(ctx, code,
        Intent(ctx, SleepCoachReceiver::class.java).setAction(kind), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Wind-down nudge 45 minutes before tonight's bedtime, and the bedtime reminder itself. */
    fun schedule(ctx: Context) {
        val pl = plan(ctx) ?: return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val base = LocalDate.ofEpochDay(Dates.today()).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        fun at(nightMin: Int): Long { var t = base + SleepCoach.clock(nightMin) * 60_000L; if (t < System.currentTimeMillis() - 60_000L) t += 86_400_000L; return t }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at(pl.bed - 45), pending(ctx, "WIND_DOWN", 7501))
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at(pl.bed), pending(ctx, "BEDTIME", 7502))
    }
    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pending(ctx, "WIND_DOWN", 7501)); am.cancel(pending(ctx, "BEDTIME", 7502))
    }

    /** Opens the clock app's "set alarm" with tomorrow's wake-up time filled in. */
    fun alarmIntent(wake: Int): Intent = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, SleepCoach.clock(wake) / 60).putExtra(AlarmClock.EXTRA_MINUTES, SleepCoach.clock(wake) % 60)
        .putExtra(AlarmClock.EXTRA_MESSAGE, "Lemy sleep coach").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notify(ctx: Context, title: String, text: String, wake: Int) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return // after a seizure: only food, drinks and sugar prompts
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sleep coach", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Wind-down and bedtime reminders" })
        val setAlarm = PendingIntent.getActivity(ctx, 7503, alarmIntent(wake), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(ctx, 7504, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, 7505, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open)
            .addAction(0, "Set alarm for ${SleepCoach.hhmm(wake)}", setAlarm).setAutoCancel(true).build())
    }
}

class SleepCoachReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val pl = SleepCoachPrefs.refresh(ctx)
                if (pl != null) when (intent.action) {
                    "WIND_DOWN" -> SleepCoachPrefs.notify(ctx, "${uk.matty77o.leanline.lemy.LemyName.value}: wind-down time",
                        "Bedtime tonight is ${SleepCoach.hhmm(pl.bed)}. Screens down, lights low, maybe a warm drink (no caffeine). Wake-up is ${SleepCoach.hhmm(pl.wake)}.", pl.wake)
                    "BEDTIME" -> SleepCoachPrefs.notify(ctx, "${uk.matty77o.leanline.lemy.LemyName.value}: bedtime",
                        "It's ${SleepCoach.hhmm(pl.bed)}: time for bed. Tomorrow's wake-up is ${SleepCoach.hhmm(pl.wake)}." +
                            if (pl.reachedGoal) " You've reached your goal times. Keep them steady." else " ${pl.nightsToGo} nights to your goal.", pl.wake)
                }
                SleepCoachPrefs.schedule(ctx)
            } finally { r.finish() }
        }
    }
}
