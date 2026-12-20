package uk.matty77o.leanline.move

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.LeanDao
import uk.matty77o.leanline.data.LeanDb
import java.util.concurrent.TimeUnit

/**
 * Leanline's own step count, from the phone's step sensor. It's used when Google Fit, Samsung Health or another app
 * isn't sending steps through Health Connect, or when the phone has counted more than they have so far (Health
 * Connect can lag by hours), so the hourly 100 steps show up straight away. Never added on top: today's steps are
 * whichever is higher, so the same walk is never counted twice. Steps you type in yourself are never changed.
 */
object PhoneSteps {
    const val SOURCE = "Phone (Leanline)"
    private const val P = "phone_steps"

    /** Pure counting so it can be tested: the sensor counts since the phone was switched on and resets on restart. */
    data class State(val day: Long, val today: Long, val lastCounter: Long?)

    fun step(s: State?, counter: Long, today: Long): State {
        if (s == null) return State(today, 0, counter)           // first ever reading: start from here
        val delta = when {
            s.lastCounter == null -> 0L
            counter < s.lastCounter -> counter                    // phone restarted: the counter began again at 0
            else -> counter - s.lastCounter
        }
        // A reading is taken just after midnight, so steps since the last one belong to the new day.
        return if (s.day == today) s.copy(today = s.today + delta, lastCounter = counter)
        else State(today, if (today == s.day + 1) delta else 0, counter)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)
    private fun load(ctx: Context) = prefs(ctx).takeIf { it.contains("day") }?.let {
        State(it.getLong("day", 0), it.getLong("today", 0), if (it.contains("last")) it.getLong("last", 0) else null)
    }

    /** Today's phone steps, if the phone is counting. */
    fun today(ctx: Context): Long? = load(ctx)?.takeIf { it.day == Dates.today() }?.today

    fun available(ctx: Context) = MoveReminder.hasStepSensor(ctx) && MoveReminder.hasStepPermission(ctx)

    /** Reads the sensor, updates today's count and, if it's higher than what's stored for today, uses it. */
    suspend fun update(ctx: Context, dao: LeanDao = LeanDb.get(ctx).dao()): Long? {
        val counter = MoveReminder.readSteps(ctx) ?: return null
        return record(ctx, dao, counter)
    }

    /** Same, with a counter value already read (the 100-steps alarm reads it itself). */
    suspend fun record(ctx: Context, dao: LeanDao, counter: Long): Long {
        val s = synchronized(this) {
            step(load(ctx), counter, Dates.today()).also { n ->
                prefs(ctx).edit().putLong("day", n.day).putLong("today", n.today).putLong("last", counter).apply()
            }
        }
        apply(dao, s.day, s.today)
        return s.today
    }

    /** Raises the day's steps to the phone's count when that's higher. Manual entries are left alone. */
    suspend fun apply(dao: LeanDao, day: Long, phone: Long) {
        if (phone <= 0) return
        val d = dao.dayNow(day) ?: DayEntity(day)
        if (d.stepsSource == "Manual") return
        if ((d.steps ?: -1) < phone) dao.saveDay(d.copy(steps = phone.toInt(), stepsSource = SOURCE))
    }

    /** Every 15 minutes in the background, plus a reading just after midnight so each day starts at 0. */
    fun schedule(ctx: Context) {
        if (!available(ctx)) return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("phone_steps", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PhoneStepsWorker>(15, TimeUnit.MINUTES).build())
        scheduleMidnight(ctx)
    }

    fun scheduleMidnight(ctx: Context) {
        val next = java.time.LocalDate.now(Dates.zone).plusDays(1).atTime(0, 1).atZone(Dates.zone).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(ctx, 7130, Intent(ctx, PhoneStepsReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }
}

class PhoneStepsWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { runCatching { PhoneSteps.update(applicationContext) }; return Result.success() }
}

/** Just after midnight (and after a restart): take a reading so steps land on the right day. */
class PhoneStepsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { runCatching { PhoneSteps.update(ctx) }; PhoneSteps.scheduleMidnight(ctx) } finally { r.finish() }
        }
    }
}
