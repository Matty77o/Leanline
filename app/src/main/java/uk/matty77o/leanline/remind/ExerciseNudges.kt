package uk.matty77o.leanline.remind

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb

/**
 * Friendly exercise suggestions: one a day ("Why not try a dance today?"), and, with type 1 or type 2 diabetes, a nudge
 * to Exercise till I'm in range when glucose is high (at most every 3 hours). Never while low, during a hypo lock or
 * after a seizure, and only between 8am and 9pm.
 */
object ExerciseNudges {
    private const val PREFS = "exercise_nudges"
    private const val CHANNEL = "exercise_nudges"
    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()

    private val DAILY = listOf(
        Triple("Why not try a dance today? 💃", "Pick a routine or freestyle to your own music. ${uk.matty77o.leanline.lemy.LemyName.value} tracks how hard you're going.", "dance"),
        Triple("Fancy a quick strength session? 💪", "A few sets at home is enough to keep muscle while you lose fat.", "strength"),
        Triple("How about a walk later? 🚶", "Track it with GPS and see your route on the map.", "track"),
        Triple("Dance break? 🎶", "Ten minutes of dancing to your favourite songs counts as exercise.", "dance"))

    suspend fun check(ctx: Context) {
        if (!enabled(ctx)) return
        val minute = Dates.nowMinute()
        if (minute !in 8 * 60 until 21 * 60) return
        val now = System.currentTimeMillis()
        // Never when exercise isn't safe: after a seizure, during a hypo lock, or low / falling.
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx, now)) return
        if (!runCatching { uk.matty77o.leanline.lemy.LemyPrefs.glucoseOkForExercise(ctx, now) }.getOrDefault(true)) return
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dao = LeanDb.get(ctx).dao()
        val profile = dao.profileNow() ?: return
        val diabetes = profile.healthProfile().diabetes
        // High: Exercise till I'm in range.
        val latest = dao.glucoseSince(now - 15 * 60_000L).maxByOrNull { it.epochMs }
        if (latest != null && uk.matty77o.leanline.ui.screens.inRangeOffered(diabetes, latest.mmol, latest.epochMs) && now - p.getLong("high_at", 0L) > 3 * 3_600_000L) {
            val v = String.format(java.util.Locale.UK, "%.1f", latest.mmol)
            if (post(ctx, 7301, "You're at $v. Exercise till you're in range?",
                    "Gentle exercise watched on your CGM. ${uk.matty77o.leanline.lemy.LemyName.value} will stop you at 7.5 and no lower." +
                        if (latest.mmol >= uk.matty77o.leanline.engine.InRangeSession.KETONE_CHECK) " Check ketones first." else "", "in_range"))
                p.edit().putLong("high_at", now).apply()
            return
        }
        // Daily idea, mid-afternoon, once a day, and not if you've already exercised today.
        val day = Dates.today()
        if (minute in 15 * 60 until 16 * 60 && p.getLong("daily_day", 0L) != day && dao.exercisesRange(day, day).isEmpty()) {
            val (title, text, page) = DAILY[(day % DAILY.size).toInt()]
            if (post(ctx, 7302, title, text, page)) p.edit().putLong("daily_day", day).apply()
        }
    }

    private fun post(ctx: Context, id: Int, title: String, text: String, page: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Exercise ideas", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("open", page)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, id, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL)).setSmallIcon(R.drawable.ic_stat_leanline).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
        return true
    }
}
