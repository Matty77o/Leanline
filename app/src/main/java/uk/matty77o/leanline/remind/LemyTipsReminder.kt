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
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.LemyTips
import uk.matty77o.leanline.setup.AppSetup
import uk.matty77o.leanline.sleep.SleepCoachPrefs
import java.time.LocalDate

/** Lemy Tips as notifications at sensible times: morning, before lunch, afternoon and an hour before bed. */
object LemyTipsReminder {
    private const val CHANNEL = "lemy_tips_v1"
    private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_tips", Context.MODE_PRIVATE)
    /** How many a day: 0 (off) to 4. */
    fun perDay(ctx: Context) = p(ctx).getInt("per_day", 2)
    fun setPerDay(ctx: Context, n: Int) { p(ctx).edit().putInt("per_day", n.coerceIn(0, 4)).apply(); schedule(ctx) }

    fun focus(ctx: Context): Set<LemyTips.Topic> = when (AppSetup.focus(ctx)) {
        AppSetup.Focus.WEIGHT -> LemyTips.focusTopics(weight = true, sugar = false, sleep = false)
        AppSetup.Focus.SUGAR_SLEEP -> LemyTips.focusTopics(weight = false, sugar = true, sleep = true)
        AppSetup.Focus.BOTH -> LemyTips.focusTopics(weight = true, sugar = true, sleep = true)
    }
    fun recent(ctx: Context): List<Int> = p(ctx).getString("recent", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
    fun remember(ctx: Context, id: Int) = p(ctx).edit().putString("recent", (recent(ctx) + id).takeLast(60).joinToString(",")).apply()

    /** Bedtime on the night clock: the sleep coach's if it's on, else 23:00. */
    fun bedNight(ctx: Context) = SleepCoachPrefs.plan(ctx)?.bed ?: (23 * 60)

    /** Times for today in minutes after midnight, by how many a day. */
    fun times(ctx: Context): List<Int> {
        val evening = ((bedNight(ctx) - 60) % 1440 + 1440) % 1440
        return when (perDay(ctx)) {
            0 -> emptyList(); 1 -> listOf(evening); 2 -> listOf(9 * 60 + 40, evening)
            3 -> listOf(9 * 60 + 40, 12 * 60 + 10, evening); else -> listOf(9 * 60 + 40, 12 * 60 + 10, 15 * 60 + 40, evening)
        }
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7701, Intent(ctx, LemyTipsReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Sets the next tip alarm (one at a time; each firing sets the next). */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ts = times(ctx)
        if (ts.isEmpty()) { am.cancel(pending(ctx)); return }
        val now = System.currentTimeMillis()
        val base = LocalDate.ofEpochDay(Dates.today()).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val next = (ts.map { base + it * 60_000L } + ts.map { base + 86_400_000L + it * 60_000L }).filter { it > now + 30_000L }.min()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(ctx))
    }

    suspend fun post(ctx: Context) {
        val prof = runCatching { LeanDb.get(ctx).dao().profileNow() }.getOrNull()
        val insulin = prof?.insulin() ?: false
        val glucose = prof?.glucoseRelevant() ?: false
        val slot = LemyTips.slotAt(Dates.nowMinute(), bedNight(ctx))
        // Lemy's own read of your data comes first; the general tips fill in when there's nothing personal to say.
        val seed = System.currentTimeMillis() / 60_000L
        val paused = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)
        val data = if (paused) null else uk.matty77o.leanline.insights.LemyInsights.tipFor(ctx, slot, seed)
        val text: String
        if (data != null) { uk.matty77o.leanline.insights.LemyInsights.rememberTip(ctx, data.id); text = data.text }
        else {
            // During a post-seizure pause, continue food, hydration, sleep and wellbeing tips but exclude every MOVE tip.
            val candidates = LemyTips.candidates(slot, focus(ctx), insulin, glucose).let { all ->
                // Calories are off too: no tips about calories, budgets or deficits.
                if (paused) all.filter { LemyTips.Topic.MOVE !in it.topics && !uk.matty77o.leanline.lemy.CalorieQuiet.mentionsCalories(it.text) } else all
            }
            val fresh = candidates.filter { it.id !in recent(ctx) }.ifEmpty { candidates }
            val tip = fresh.getOrNull(((seed % fresh.size.coerceAtLeast(1)).toInt()).coerceAtLeast(0)) ?: return
            remember(ctx, tip.id); p(ctx).edit().putInt("last_id", tip.id).apply(); text = tip.text
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "${uk.matty77o.leanline.lemy.LemyName.value} Tips", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Healthy-habit tips at sensible times of day" })
        val open = PendingIntent.getActivity(ctx, 7702, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, 7703, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value} tip · ${slot.label.lowercase().replaceFirstChar { it.uppercase() }}").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setColor(0xFFCD781E.toInt())
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

class LemyTipsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) LemyTipsReminder.post(ctx)
                LemyTipsReminder.schedule(ctx)
            } finally { r.finish() }
        }
    }
}
