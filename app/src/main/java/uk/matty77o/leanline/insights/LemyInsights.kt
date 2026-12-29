package uk.matty77o.leanline.insights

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
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.PersonalData
import uk.matty77o.leanline.engine.DataTips
import uk.matty77o.leanline.engine.DayData
import uk.matty77o.leanline.engine.LemyStory
import uk.matty77o.leanline.engine.LemyTips
import uk.matty77o.leanline.engine.Patterns
import uk.matty77o.leanline.engine.WeekSummary
import java.time.DayOfWeek
import java.time.LocalDate

/** Everything Lemy says from the person's own data: patterns, data tips and the daily and weekly stories. */
object LemyInsights {
    class Snapshot(val days: List<DayData>, val patterns: List<Patterns.Pattern>, val tips: List<DataTips.Tip>, val ctx: LemyStory.Context)

    private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_insights", Context.MODE_PRIVATE)
    private var cache: Pair<Long, Snapshot>? = null

    fun autoShow(ctx: Context) = p(ctx).getBoolean("auto", true)
    fun setAutoShow(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("auto", on).apply()
    fun notify(ctx: Context) = p(ctx).getBoolean("notify", true)
    fun setNotify(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("notify", on).apply(); schedule(ctx) }

    /** Reads the last 4 weeks (cached for 10 minutes). */
    suspend fun snapshot(ctx: Context, force: Boolean = false): Snapshot {
        val now = System.currentTimeMillis()
        cache?.let { (t, s) -> if (!force && now - t < 600_000L) return s }
        val today = Dates.today()
        val days = PersonalData.days(ctx, today - 34, today)
        val prof = LeanDb.get(ctx).dao().profileNow()
        val glucose = prof?.glucoseRelevant() == true
        val lemy = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE)
        val protein = lemy.getFloat("protein_target", 0f).toDouble().takeIf { it > 0 }
        val water = lemy.getInt("water_target", 0).takeIf { it > 0 }
        val stepGoal = lemy.getInt("step_goal", 10_000)
        // Patterns: last 28 days, not counting today (still in progress)
        val patterns = Patterns.find(days.filter { it.day in today - 28 until today }, glucose)
        val focus = lemy.getString("focus", "CALORIES")
        val limits = buildMap {
            listOf("CARBS" to "carbs_target", "SUGARS" to "sugars_target", "FAT" to "fat_target", "SAT_FAT" to "satfat_target", "SALT" to "salt_target")
                .forEach { (k, pref) -> lemy.getFloat(pref, 0f).takeIf { it > 0 }?.let { put(k, it.toDouble()) } } }
        val tips = DataTips.make(days.filter { it.day in today - 14 until today }, protein, patterns, days.lastOrNull(), limits, focus)
        val name = ctx.getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", null)
        val bed = uk.matty77o.leanline.sleep.SleepCoachPrefs.plan(ctx)?.bed
        val focusTarget = when (focus) { "PROTEIN" -> protein; "FIBRE" -> lemy.getFloat("fibre_target", 0f).toDouble().takeIf { it > 0 }; else -> limits[focus] }
        // Every weigh-in (one per day, the lightest reading that day being the most comparable), for "On this day".
        val history = runCatching { LeanDb.get(ctx).dao().allWeights() }.getOrDefault(emptyList())
            .groupBy { it.epochDay }.map { (d, l) -> d to l.minOf { it.morningKg ?: it.kg } }.sortedBy { it.first }
        val s = Snapshot(days, patterns, tips, LemyStory.Context(name, protein, water, stepGoal, glucose, patterns, tips, bed, focus, focusTarget, history))
        cache = now to s
        return s
    }

    suspend fun story(ctx: Context, kind: LemyStory.Kind): LemyStory.Story {
        val s = snapshot(ctx, force = true)
        val today = Dates.today()
        return when (kind) {
            LemyStory.Kind.MORNING -> LemyStory.morning(s.days, today, s.ctx)
            LemyStory.Kind.EVENING -> LemyStory.evening(s.days, today, s.ctx)
            LemyStory.Kind.YEAR -> uk.matty77o.leanline.engine.LemyYear.story(YearData.input(ctx, wrappedYear() ?: LocalDate.ofEpochDay(today).year))
            LemyStory.Kind.WEEK -> {
                // The last full 7 days, ending yesterday (or today on Sunday evening).
                val end = if (LocalDate.ofEpochDay(today).dayOfWeek == DayOfWeek.SUNDAY && Dates.nowMinute() >= 17 * 60) today else today - 1
                val w = WeekSummary.build(s.days, end - 6, end, s.ctx.proteinTarget, s.days)
                LemyStory.week(s.days, w, s.ctx)
            }
        }
    }

    // ---------- Data-based tips ----------
    private fun recentTips(ctx: Context) = p(ctx).getString("recent_tips", "").orEmpty().split(',').filter { it.isNotEmpty() }
    fun rememberTip(ctx: Context, id: String) = p(ctx).edit().putString("recent_tips", (recentTips(ctx) + id).takeLast(12).joinToString(",")).apply()

    /** A data tip for this time of day, or null so the caller falls back to Lemy's general tips. */
    suspend fun tipFor(ctx: Context, slot: LemyTips.Slot, seed: Long): DataTips.Tip? =
        runCatching { DataTips.pick(snapshot(ctx).tips, slot, recentTips(ctx).takeLast(4), seed) }.getOrNull()

    // ---------- When to show the stories ----------
    fun morningTime(ctx: Context): Int = p(ctx).getInt("morning_min", 8 * 60 + 15)
    fun eveningTime(ctx: Context): Int {
        val bed = uk.matty77o.leanline.remind.LemyTipsReminder.bedNight(ctx)
        return ((bed - 90) % 1440 + 1440) % 1440
    }
    private fun seenKey(kind: LemyStory.Kind) = "seen_${kind.name}"
    private fun keyFor(kind: LemyStory.Kind) = when (kind) { LemyStory.Kind.WEEK -> weekKey(); LemyStory.Kind.YEAR -> (wrappedYear() ?: 0).toLong(); else -> Dates.today() }
    fun markSeen(ctx: Context, kind: LemyStory.Kind) = p(ctx).edit().putLong(seenKey(kind), keyFor(kind)).apply()
    /** The year Lemy Wrapped is for right now (1 Dec to 15 Jan), or null outside that time. */
    fun wrappedYear(): Int? = uk.matty77o.leanline.engine.LemyYear.yearFor(LocalDate.ofEpochDay(Dates.today()))
    private fun weekKey() = Dates.today() - (LocalDate.ofEpochDay(Dates.today()).dayOfWeek.value % 7)   // the most recent Sunday

    fun seen(ctx: Context, kind: LemyStory.Kind) = p(ctx).getLong(seenKey(kind), -1) == keyFor(kind)

    /** Which story (if any) to open automatically when the app opens now. */
    fun dueNow(ctx: Context): LemyStory.Kind? {
        if (!autoShow(ctx)) return null
        val now = Dates.nowMinute(); val today = Dates.today()
        val dow = LocalDate.ofEpochDay(today).dayOfWeek
        if (festive(today) && !seen(ctx, LemyStory.Kind.YEAR)) return LemyStory.Kind.YEAR
        if (dow == DayOfWeek.SUNDAY && now >= 19 * 60 && p(ctx).getLong(seenKey(LemyStory.Kind.WEEK), -1) != weekKey()) return LemyStory.Kind.WEEK
        val eve = eveningTime(ctx)
        val evening = if (eve >= 12 * 60) now >= eve else now >= eve && now < 12 * 60
        if (evening && p(ctx).getLong(seenKey(LemyStory.Kind.EVENING), -1) != today) return LemyStory.Kind.EVENING
        if (now in 5 * 60 until 12 * 60 && now >= morningTime(ctx) - 120 && p(ctx).getLong(seenKey(LemyStory.Kind.MORNING), -1) != today) return LemyStory.Kind.MORNING
        return null
    }

    /** Christmas Eve to New Year's Day: when Wrapped plays by itself and the morning notification wishes you well. */
    fun festive(day: Long): Boolean { val d = LocalDate.ofEpochDay(day); return (d.monthValue == 12 && d.dayOfMonth >= 24) || (d.monthValue == 1 && d.dayOfMonth == 1) }

    // ---------- Notifications ----------
    private const val CHANNEL = "lemy_insights_v1"
    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7801, Intent(ctx, LemyInsightsReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!notify(ctx)) { am.cancel(pending(ctx)); return }
        val now = System.currentTimeMillis()
        val base = LocalDate.ofEpochDay(Dates.today()).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val times = listOf(morningTime(ctx), eveningTime(ctx)).flatMap { m -> listOf(base + m * 60_000L, base + 86_400_000L + m * 60_000L) } +
            (0..7).map { base + it * 86_400_000L + 19 * 3_600_000L }.filter { LocalDate.ofEpochDay(Dates.today() + (it - base) / 86_400_000L).dayOfWeek == DayOfWeek.SUNDAY }
        val at = times.filter { it > now + 30_000L }.min()
        if (uk.matty77o.leanline.move.MoveReminder.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun kindForNow(): LemyStory.Kind {
        val now = Dates.nowMinute()
        val sunday = LocalDate.ofEpochDay(Dates.today()).dayOfWeek == DayOfWeek.SUNDAY
        if (now in 4 * 60 until 12 * 60 && festive(Dates.today()) && wrappedYear() != null) return LemyStory.Kind.YEAR
        return when { sunday && now in (18 * 60 + 55)..(19 * 60 + 30) -> LemyStory.Kind.WEEK; now in 4 * 60 until 12 * 60 -> LemyStory.Kind.MORNING; else -> LemyStory.Kind.EVENING }
    }

    fun post(ctx: Context, kind: LemyStory.Kind) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "${uk.matty77o.leanline.lemy.LemyName.value}'s insights", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "${uk.matty77o.leanline.lemy.LemyName.value}'s daily and weekly look at your data" })
        val (title, text) = when (kind) {
            LemyStory.Kind.MORNING -> "${uk.matty77o.leanline.lemy.LemyName.value}'s morning insights" to "How yesterday went and one thing to focus on today. Tap to watch."
            LemyStory.Kind.EVENING -> "${uk.matty77o.leanline.lemy.LemyName.value}'s evening insights" to "Your day in numbers, your wins and a plan for tomorrow. Tap to watch."
            LemyStory.Kind.WEEK -> "${uk.matty77o.leanline.lemy.LemyName.value}'s week is ready" to "A detailed look back at your week. Watch it or save it as a PDF."
            LemyStory.Kind.YEAR -> {
                val d = LocalDate.ofEpochDay(Dates.today())
                when {
                    d.monthValue == 12 && d.dayOfMonth == 25 -> "🎄 Merry Christmas from ${uk.matty77o.leanline.lemy.LemyName.value}!" to "Your ${uk.matty77o.leanline.lemy.LemyName.value} Wrapped is ready: your whole year in one story. Sound on!"
                    d.monthValue == 1 -> "🎆 Happy New Year from ${uk.matty77o.leanline.lemy.LemyName.value}!" to "Before we start the new year, here's a look back at the last one. Sound on!"
                    else -> "🎁 Your ${uk.matty77o.leanline.lemy.LemyName.value} Wrapped is ready" to "Your year with Lemy: top foods, steps, streaks and your title for the year."
                }
            }
        }
        val open = PendingIntent.getActivity(ctx, 7802 + kind.ordinal, StoryActivity.intent(ctx, kind), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return // after a seizure: only food, drinks and sugar prompts
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, 7810 + kind.ordinal, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setColor(0xFFCD781E.toInt())
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

class LemyInsightsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && LemyInsights.notify(ctx))
                    LemyInsights.kindForNow().let { k -> LemyInsights.post(ctx, if (k == LemyStory.Kind.YEAR && LemyInsights.seen(ctx, k)) LemyStory.Kind.MORNING else k) }
                LemyInsights.schedule(ctx)
            } finally { r.finish() }
        }
    }
}
