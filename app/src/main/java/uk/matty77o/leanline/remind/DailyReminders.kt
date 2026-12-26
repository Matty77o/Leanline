package uk.matty77o.leanline.remind

import android.Manifest
import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.Overrides
import uk.matty77o.leanline.engine.PhoneSleepEstimator
import uk.matty77o.leanline.engine.ScreenStateEvent
import uk.matty77o.leanline.engine.TargetCalculator
import uk.matty77o.leanline.ui.Calc
import java.time.ZoneId
import java.util.concurrent.TimeUnit

data class MealReminderSettings(
    val breakfast: Boolean = true,
    val lunch: Boolean = true,
    val dinner: Boolean = true,
    val calorieNudge: Boolean = true,
    val breakfastHour: Int = 8,
    val lunchHour: Int = 13,
    val dinnerHour: Int = 18,
    val calorieHour: Int = 20,
    val bedtimeReminder: Boolean = true,
    val weeklyWeighIn: Boolean = true,
    /** Wind-down reminder time, minutes after midnight (21:00–23:30). */
    val windDownMinute: Int = 23 * 60 + 30
)

/** After a weigh-in on a full stomach, the next morning gets a 9am "weigh before breakfast" reminder. */
object CleanWeighIn {
    const val FOLLOW_UP_DAY = "followup_weigh_day"
    fun askFor(ctx: Context, day: Long) =
        ctx.getSharedPreferences("meal_reminders", Context.MODE_PRIVATE).edit().putLong(FOLLOW_UP_DAY, day).apply()
}

object WeighInReminderSchedule {
    /** Remind weekly only after a week without a new reading, and never more than once per seven days. */
    fun shouldRemind(today: Long, latestWeightDay: Long, lastReminderDay: Long?): Boolean {
        if (today - latestWeightDay < 7L) return false
        if (lastReminderDay != null && today - lastReminderDay < 7L) return false
        return true
    }
}

object MealReminderPrefs {
    private const val PREFS = "meal_reminders"
    fun get(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let {
        MealReminderSettings(
            it.getBoolean("breakfast", true), it.getBoolean("lunch", true),
            it.getBoolean("dinner", true), it.getBoolean("calories", true),
            it.getInt("breakfast_hour", 8).coerceIn(5, 11),
            it.getInt("lunch_hour", 13).coerceIn(11, 15),
            it.getInt("dinner_hour", 18).coerceIn(16, 22),
            it.getInt("calorie_hour", 20).coerceIn(17, 22),
            it.getBoolean("bedtime_reminder", true),
            it.getBoolean("weekly_weigh_in", true),
            it.getInt("wind_down_min", 23 * 60 + 30).coerceIn(21 * 60, 23 * 60 + 30)
        )
    }
    fun save(ctx: Context, s: MealReminderSettings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("breakfast", s.breakfast).putBoolean("lunch", s.lunch)
            .putBoolean("dinner", s.dinner).putBoolean("calories", s.calorieNudge)
            .putInt("breakfast_hour", s.breakfastHour).putInt("lunch_hour", s.lunchHour)
            .putInt("dinner_hour", s.dinnerHour).putInt("calorie_hour", s.calorieHour)
            .putBoolean("bedtime_reminder", s.bedtimeReminder).putBoolean("weekly_weigh_in", s.weeklyWeighIn)
            .putInt("wind_down_min", s.windDownMinute).apply()
        schedule(ctx)
    }
    fun schedule(ctx: Context) {
        val s = get(ctx)
        val wm = WorkManager.getInstance(ctx)
        if (!s.breakfast && !s.lunch && !s.dinner && !s.calorieNudge && !s.bedtimeReminder && !s.weeklyWeighIn) {
            wm.cancelUniqueWork("meal-reminders")
        } else {
            wm.enqueueUniquePeriodicWork(
                "meal-reminders", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<MealReminderWorker>(15, TimeUnit.MINUTES, 5, TimeUnit.MINUTES).build()
            )
        }
    }
    fun markSent(ctx: Context, key: String, day: Long) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("sent_$key", day).apply()
    }
    fun wasSent(ctx: Context, key: String, day: Long) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("sent_$key", Long.MIN_VALUE) == day
}

object SleepTracking {
    private const val PREFS = "phone_sleep_tracking"
    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false)
    fun hasUsageAccess(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }
    fun enable(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", true).apply()
        schedule(ctx)
    }
    fun openAccessSettings(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled(ctx)) {
            wm.cancelUniqueWork("sleep-capture")
            return
        }
        wm.enqueueUniquePeriodicWork(
            "sleep-capture", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SleepCaptureWorker>(6, TimeUnit.HOURS).build()
        )
        captureSoon(ctx)
    }
    fun captureSoon(ctx: Context) {
        if (!enabled(ctx)) return
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "sleep-capture-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SleepCaptureWorker>().build()
        )
    }
    suspend fun capture(ctx: Context): Boolean {
        if (!enabled(ctx) || !hasUsageAccess(ctx)) return false
        val manager = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val stream = manager.queryEvents(now - 36L * 60 * 60 * 1000, now)
        val event = UsageEvents.Event()
        val states = mutableListOf<ScreenStateEvent>()
        while (stream.hasNextEvent()) {
            stream.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> states += ScreenStateEvent(event.timeStamp, false)
                UsageEvents.Event.SCREEN_INTERACTIVE -> states += ScreenStateEvent(event.timeStamp, true)
            }
        }
        val window = PhoneSleepEstimator.infer(states, now, ZoneId.systemDefault()) ?: return false
        val dao = LeanDb.get(ctx).dao()
        val old = dao.dayNow(window.wakeEpochDay) ?: DayEntity(window.wakeEpochDay)
        // Never replace a Health Connect or manually recorded sleep value.
        if (old.sleepHours != null && old.sleepSource?.startsWith("Phone-use estimate") != true) return false
        dao.saveDay(old.copy(
            sleepHours = window.hours,
            bedtimeMin = window.bedtimeMinute,
            wakeMin = window.wakeMinute,
            sleepSource = "Phone-use estimate · screen-off window"
        ))
        return true
    }
}

class SleepCaptureWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        runCatching { SleepTracking.capture(applicationContext); Result.success() }.getOrElse { Result.retry() }
}

class MealReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = MealReminderPrefs.get(ctx)
        val minute = Dates.nowMinute()
        val day = Dates.today()
        if (s.breakfast) due(ctx, "breakfast", day, minute, s.breakfastHour * 60, 30, 21,
            "Breakfast has left three voicemails. It would quite like a reply.",
            "The breakfast committee is meeting. You're invited. 🥐")
        if (s.lunch) due(ctx, "lunch", day, minute, s.lunchHour * 60, 30, 22,
            "Lunch called. It says this meeting could have been a sandwich.",
            "A tiny lunchtime plot twist? Your fork is standing by. 🥪")
        if (s.dinner) due(ctx, "dinner", day, minute, s.dinnerHour * 60, 30, 23,
            "Dinner o'clock. The peas are getting impatient.",
            "Your evening meal would like to make a brief appearance. 🍽️")
        if (s.calorieNudge && minute in (s.calorieHour * 60)..(s.calorieHour * 60 + 20) && !MealReminderPrefs.wasSent(ctx, "calories", day)) {
            calorieNudge(ctx, day)
        }
        if (s.bedtimeReminder) due(ctx, "bedtime", day, minute, s.windDownMinute, 29, 25,
            "Time to start winding down 🌙",
            "Your pillow has requested your presence. Screens down, lights low — a regular bedtime helps appetite as well as energy.")
        if (minute in (9 * 60)..(9 * 60 + 44)) followUpWeighIn(ctx, day)
        if (s.weeklyWeighIn && minute in (9 * 60 + 15)..(10 * 60 + 15)) weeklyWeighIn(ctx, day)
        if (minute in (17 * 60)..(17 * 60 + 44)) pantryCheck(ctx, day)
        runCatching { ExerciseNudges.check(ctx) }
        return Result.success()
    }

    /** At 5pm, at most every 3 days: What have I got is empty, or things have just been used up. */
    private suspend fun pantryCheck(ctx: Context, day: Long) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return // not a chore to nag about after a seizure
        val p = ctx.getSharedPreferences("pantry_nudge", Context.MODE_PRIVATE)
        if (!p.getBoolean("on", true) || day - p.getLong("last", 0) < 3) return
        val items = uk.matty77o.leanline.data.LeanDb.get(ctx).dao().pantryNow()
        val stock = items.map { uk.matty77o.leanline.engine.PantryStock.Item(it.name, it.brand, it.barcode, it.portionG, it.packG, it.count, it.gramsLeft) }
        val inStock = stock.count { uk.matty77o.leanline.engine.PantryStock.inStock(it) }
        // Only things that have run out since the last nudge.
        val told = p.getStringSet("told", emptySet()) ?: emptySet()
        val allUsed = items.filterIndexed { i, _ -> !uk.matty77o.leanline.engine.PantryStock.inStock(stock[i]) }.map { it.uid }.toSet()
        val usedUp = items.filter { it.uid in allUsed && it.uid !in told }.map { it.name }
        val sent = when {
            inStock == 0 -> post(ctx, 27, "What have I got is empty",
                "Scan or add what's in your fridge, freezer and cupboard so ${uk.matty77o.leanline.lemy.LemyName.value} can suggest snacks and meals from it.")
            usedUp.isNotEmpty() -> post(ctx, 27, "Used up: " + usedUp.take(3).joinToString(", ") + (if (usedUp.size > 3) " and more" else ""),
                "Restock them in What have I got when you buy more, or remove them.")
            else -> false
        }
        if (sent) p.edit().putLong("last", day).putStringSet("told", allUsed).apply()
    }

    private fun due(ctx: Context, key: String, day: Long, minute: Int, at: Int, window: Int, id: Int, vararg messages: String) {
        if (minute !in at..(at + window) || MealReminderPrefs.wasSent(ctx, key, day)) return
        val title = when (key) { "breakfast" -> "Breakfast o'clock"; "lunch" -> "Lunch o'clock"; "bedtime" -> "Bedtime"; else -> "Dinner o'clock" }
        val channel = if (key == "bedtime") "sleep_v2" else "meals_v2"
        if (post(ctx, id, title, messages[if (day % 2L == 0L) 0 else 1], channel)) {
            MealReminderPrefs.markSent(ctx, key, day)
        }
    }

    /** After a weigh-in on a full stomach, ask for a clean one at 9am the next day (unless you've already weighed). */
    private suspend fun followUpWeighIn(ctx: Context, today: Long) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return // after a seizure: only food, drinks and sugar prompts
        val prefs = ctx.getSharedPreferences("meal_reminders", Context.MODE_PRIVATE)
        if (prefs.getLong(CleanWeighIn.FOLLOW_UP_DAY, Long.MIN_VALUE) != today || MealReminderPrefs.wasSent(ctx, "followup_weigh", today)) return
        if (LeanDb.get(ctx).dao().allWeights().any { it.epochDay == today }) return
        if (post(ctx, 27, "Empty-stomach weigh-in",
                "Yesterday's weigh-in was after eating. Step on the scales now, after the toilet and before breakfast, for a clean reading.", "weight_v2")) {
            MealReminderPrefs.markSent(ctx, "followup_weigh", today)
        }
    }

    private suspend fun weeklyWeighIn(ctx: Context, today: Long) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return
        val dao = LeanDb.get(ctx).dao()
        val profile = dao.profileNow() ?: return
        val weights = dao.allWeights()
        val latestDay = weights.maxOfOrNull { it.epochDay } ?: profile.startEpochDay
        val prefs = ctx.getSharedPreferences("meal_reminders", Context.MODE_PRIVATE)
        val savedReminderDay = prefs.getLong("last_weekly_weigh_in_reminder", Long.MIN_VALUE)
        val lastReminderDay = savedReminderDay.takeUnless { it == Long.MIN_VALUE }
        if (!WeighInReminderSchedule.shouldRemind(today, latestDay, lastReminderDay)) return
        val message = "It's been at least a week since your last weigh-in. For a consistent comparison, use the same scales in the morning, after the toilet and before food or drink, wearing similar light clothing."
        if (post(ctx, 26, "Time for your weekly weigh-in", message, "weight_v2")) {
            prefs.edit().putLong("last_weekly_weigh_in_reminder", today).apply()
        }
    }

    private suspend fun calorieNudge(ctx: Context, day: Long) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return // no calorie budget talk while there's no deficit after a seizure
        val dao = LeanDb.get(ctx).dao()
        val profile = dao.profileNow() ?: return
        val logs = dao.logsRange(day, day)
        if (logs.isEmpty()) return
        val weights = dao.allWeights()
        val latest = weights.maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))
        val metabolic = Calc.metabolic(profile, profile.weeklyExerciseKcal, latest?.bodyFatPct)
        val targets = TargetCalculator.compute(
            metabolic, latest?.kg ?: profile.startWeightKg, profile.targetWeightKg, profile.goalKgPerWeek,
            overrides = Overrides(profile.overrideKcal, profile.overrideProtein, profile.overrideFat, profile.overrideCarbs),
            health = profile.healthProfile()
        )
        val remaining = (targets.kcal - logs.sumOf { it.kcal }).toInt()
        if (remaining !in 150..1000) return
        // With sugar, fat or salt in the big ring, don't suggest "something you fancy" when that's nearly used up.
        val lp = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE)
        val fm = lp.getString("focus", null)?.let { n -> uk.matty77o.leanline.engine.TodayRings.Metric.entries.firstOrNull { it.name == n } }
        val fe = lp.getFloat("focus_eaten", -1f).toDouble(); val ft = lp.getFloat("focus_target", 0f).toDouble()
        val nearLimit = fm != null && fm.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT && fe >= 0 && ft > 0 && fe >= ft * 0.85 &&
            uk.matty77o.leanline.engine.TodayRings.foodValue(fm, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0) != null
        val body = if (nearLimit) "Roughly $remaining kcal remain, but you've had ${uk.matty77o.leanline.engine.TodayRings.foodText(fm!!, fe)} of your ${uk.matty77o.leanline.engine.TodayRings.fmt(fm, ft)} g, so pick something low in ${fm.label.lowercase()} if you're hungry."
            else "Your diary suggests roughly $remaining kcal remain. If you're hungry, there's room for something you fancy."
        if (post(ctx, 24, "A little room in today's food budget", body, "calories_v2")) {
            MealReminderPrefs.markSent(ctx, "calories", day)
        }
    }

    private fun post(ctx: Context, id: Int, title: String, rawMessage: String, channelId: String = "meals_v2"): Boolean {
        // On a break there's no calorie logging at all, so no meal reminders.
        if (channelId == "meals_v2" && id != 27 && uk.matty77o.leanline.data.BreakPrefs.active(ctx)) return false
        // Feast days: unlimited, no logging needed, so no meal reminders either.
        if (channelId == "meals_v2" && id != 27 && uk.matty77o.leanline.engine.FeastDays.isFeast(uk.matty77o.leanline.data.Dates.today())) return false
        // After a seizure, logging is optional: meal reminders say so.
        val message = if (channelId == "meals_v2" && id != 27 && uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) "$rawMessage Only if you're up to it: logging is optional for now." else rawMessage
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        uk.matty77o.leanline.track.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = ctx.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(channelId)
            if (channel == null || channel.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
        }
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(ctx, channelId).setSmallIcon(R.drawable.ic_stat_leanline)
            .setContentTitle(title).setContentText(message).setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(id, notification)
        return true
    }
}
