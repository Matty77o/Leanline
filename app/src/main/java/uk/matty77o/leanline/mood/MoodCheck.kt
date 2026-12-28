package uk.matty77o.leanline.mood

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
import uk.matty77o.leanline.engine.MoodCoach
import uk.matty77o.leanline.move.MoveReminder
import uk.matty77o.leanline.track.WalkTrackerService
import java.time.LocalDate

/** Mood check-ins at 10:00, 15:00 and 22:00, and the follow-up check that the promised movement happened. */
object MoodCheck {
    private const val CHANNEL = "mood_v1"
    private const val ASK_ID = 7801
    private const val RESULT_ID = 7802
    const val ACTION_ASK = "uk.matty77o.leanline.MOOD_ASK"
    const val ACTION_CHECK = "uk.matty77o.leanline.MOOD_CHECK"
    const val ACTION_YES = "uk.matty77o.leanline.MOOD_YES"
    const val ACTION_NO = "uk.matty77o.leanline.MOOD_NO"

    private fun p(ctx: Context) = ctx.getSharedPreferences("mood", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("on", on).apply(); schedule(ctx) }

    private fun pending(ctx: Context, action: String, code: Int, extra: Long = 0) = PendingIntent.getBroadcast(ctx, code,
        Intent(ctx, MoodReceiver::class.java).setAction(action).putExtra("id", extra), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Next of 10:00 / 15:00 / 22:00. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, ACTION_ASK, 7803)
        if (!enabled(ctx)) { am.cancel(pi); return }
        val base = LocalDate.ofEpochDay(Dates.today()).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val next = MoodCoach.Slot.entries.flatMap { listOf(base + it.minute * 60_000L, base + 86_400_000L + it.minute * 60_000L) }.filter { it > now + 30_000L }.min()
        // Exact when allowed, so it arrives on the dot (Samsung can otherwise delay or drop inexact alarms).
        if (uk.matty77o.leanline.move.MoveReminder.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "${uk.matty77o.leanline.lemy.LemyName.value}: how are you feeling?", NotificationManager.IMPORTANCE_HIGH).apply { description = "Mood check-ins at 10am, 3pm and 10pm" })
    }

    fun ask(ctx: Context) {
        channel(ctx)
        val slot = MoodCoach.slotFor(Dates.nowMinute())
        val open = PendingIntent.getActivity(ctx, ASK_ID, Intent(ctx, MoodActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, ctx.getSystemService(NotificationManager::class.java), ASK_ID, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL))
            .setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy).setColor(0xFFCD781E.toInt())
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value}: how are you feeling this ${slot.label.lowercase()}?").setContentText("Tap to tell me. It takes 5 seconds.")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true).build())
    }

    /** Called when "I'll do it" is pressed: remember where steps were, and start GPS for anything outside. */
    fun promise(ctx: Context, moodId: Long, move: MoodCoach.Move, stepsNow: Long?) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return
        p(ctx).edit().putLong("steps_$moodId", stepsNow ?: -1).putString("move_$moodId", move.id).apply()
        if (move.outside) runCatching { WalkTrackerService.start(ctx) }
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + (move.minutes + 20) * 60_000L, pending(ctx, ACTION_CHECK, 7810 + (moodId % 50).toInt(), moodId))
    }

    suspend fun check(ctx: Context, moodId: Long) {
        val dao = LeanDb.get(ctx).dao()
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) {
            dao.mood(moodId)?.takeIf { it.done == null }?.let { dao.updateMood(it.copy(done = false, checkedMs = System.currentTimeMillis())) }
            return
        }
        val m = dao.mood(moodId) ?: return
        if (m.done != null) return
        val move = MoodCoach.ALL.firstOrNull { it.id == p(ctx).getString("move_$moodId", null) } ?: return
        val start = p(ctx).getLong("steps_$moodId", -1)
        val now = MoveReminder.readSteps(ctx)
        val since = if (start >= 0 && now != null) (now - start).coerceAtLeast(0) else null
        val gps = if (move.outside) WalkTrackerService.state.value.takeIf { it.running }?.distanceM else null
        if (move.outside && WalkTrackerService.state.value.running) runCatching { WalkTrackerService.stop(ctx) }   // saves the walk
        when (MoodCoach.done(move, since, gps)) {
            true -> { dao.updateMood(m.copy(done = true, checkedMs = System.currentTimeMillis())); result(ctx, "${uk.matty77o.leanline.lemy.LemyName.value} is proud", MoodCoach.doneLine(move), false, moodId) }
            false -> { dao.updateMood(m.copy(done = false, checkedMs = System.currentTimeMillis()))
                result(ctx, "${uk.matty77o.leanline.lemy.LemyName.value} is a bit upset", (if (move.outside && (gps ?: 0.0) < (move.outsideMetres ?: 0)) "That didn't look like you went outside. " else "") + MoodCoach.GIVE_UP, false, moodId) }
            null -> result(ctx, "${uk.matty77o.leanline.lemy.LemyName.value}: did you do it?", "Did you manage ${move.text}? I couldn't read your steps.", true, moodId)
        }
    }

    suspend fun answer(ctx: Context, moodId: Long, yes: Boolean) {
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return
        val dao = LeanDb.get(ctx).dao()
        val m = dao.mood(moodId) ?: return
        dao.updateMood(m.copy(done = yes, checkedMs = System.currentTimeMillis()))
        val move = MoodCoach.ALL.firstOrNull { it.id == p(ctx).getString("move_$moodId", null) } ?: MoodCoach.STROLL
        result(ctx, if (yes) "${uk.matty77o.leanline.lemy.LemyName.value} is proud" else "${uk.matty77o.leanline.lemy.LemyName.value} is a bit upset", if (yes) MoodCoach.doneLine(move) else MoodCoach.GIVE_UP, false, moodId)
    }

    private fun result(ctx: Context, title: String, text: String, askYesNo: Boolean, moodId: Long) {
        channel(ctx)
        val b = NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy).setColor(0xFFCD781E.toInt())
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true)
        if (askYesNo) {
            b.addAction(0, "Yes, done", pending(ctx, ACTION_YES, 7860 + (moodId % 50).toInt(), moodId))
            b.addAction(0, "No", pending(ctx, ACTION_NO, 7910 + (moodId % 50).toInt(), moodId))
        }
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, ctx.getSystemService(NotificationManager::class.java), RESULT_ID, b.build())
    }
}

class MoodReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = intent.getLongExtra("id", 0)
                when (intent.action) {
                    MoodCheck.ACTION_ASK -> { if (MoodCheck.enabled(ctx)) MoodCheck.ask(ctx); MoodCheck.schedule(ctx) }
                    MoodCheck.ACTION_CHECK -> MoodCheck.check(ctx, id)
                    MoodCheck.ACTION_YES -> MoodCheck.answer(ctx, id, true)
                    MoodCheck.ACTION_NO -> MoodCheck.answer(ctx, id, false)
                    else -> MoodCheck.schedule(ctx)   // boot / update
                }
            } finally { r.finish() }
        }
    }
}
