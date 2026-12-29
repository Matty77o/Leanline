package uk.matty77o.leanline.motivate

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import java.time.LocalDate
import java.time.ZoneId

/**
 * Late-evening safety check: if what's logged today is still under the adult minimum
 * (1500 kcal men, 1200 kcal women, the same floor the targets use), a full-screen warning with a siren.
 * Checks at the chosen time, then once an hour until 10pm, unless you've dealt with it.
 */
object LowFoodAlarm {
    private const val PREFS = "low_food_alarm"
    const val CHANNEL = "low_food_siren_v1"
    const val NOTIF = 7301
    const val LAST_CHECK_MIN = 22 * 60
    val START_CHOICES = listOf(19 * 60, 20 * 60, 21 * 60)

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("enabled", true)
    fun startMin(ctx: Context) = p(ctx).getInt("start", 20 * 60)
    fun setStart(ctx: Context, m: Int) { p(ctx).edit().putInt("start", m).apply(); scheduleNext(ctx) }
    fun setEnabled(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("enabled", on).apply()
        if (on) scheduleNext(ctx) else { cancel(ctx); stopSiren(); ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF) }
    }
    /** "I've eaten, just not logged it" or "Log food": no more warnings today. */
    fun quietToday(ctx: Context) {
        p(ctx).edit().putLong("quiet_day", Dates.today()).apply()
        stopSiren(); ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF); scheduleNext(ctx)
    }
    private fun quiet(ctx: Context) = p(ctx).getLong("quiet_day", -1) == Dates.today()

    /** The minimum for this person, and what's logged today. Null if there's no profile yet. */
    suspend fun status(ctx: Context): Pair<Double, Double>? {
        val dao = LeanDb.get(ctx).dao()
        val prof = dao.profileNow() ?: return null
        val floor = if (prof.sex == "MALE") 1500.0 else 1200.0
        return floor to dao.logsNow(Dates.today()).sumOf { it.kcal }
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7300, Intent(ctx, LowFoodReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun scheduleNext(ctx: Context) {
        if (!enabled(ctx)) return
        val now = Dates.nowMinute()
        val start = startMin(ctx)
        val today = Dates.today()
        val (day, m) = when {
            quiet(ctx) -> today + 1 to start
            now < start -> today to start
            now < LAST_CHECK_MIN -> today to (now / 60 + 1) * 60   // next hour on the hour
            else -> today + 1 to start
        }
        at(ctx, LocalDate.ofEpochDay(day).atTime(m.coerceAtMost(LAST_CHECK_MIN) / 60, m.coerceAtMost(LAST_CHECK_MIN) % 60)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
    fun snooze(ctx: Context, minutes: Int) = at(ctx, System.currentTimeMillis() + minutes * 60_000L)
    private fun at(ctx: Context, millis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(ctx))
    }
    fun cancel(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))

    fun sirenUri(ctx: Context): Uri = Uri.parse("android.resource://${ctx.packageName}/${R.raw.lemy_siren}")

    fun show(ctx: Context, floor: Double, eaten: Double) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Not eaten enough warning", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Full-screen warning with a siren if you're still under the adult minimum late in the evening"
                setSound(sirenUri(ctx), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true); vibrationPattern = longArrayOf(0, 700, 300, 700)
                setBypassDnd(false)
            })
        val open = PendingIntent.getActivity(ctx, 7302, Intent(ctx, LowFoodActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val short = (floor - eaten).coerceAtLeast(0.0).toInt()
        nm.notify(NOTIF, NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lemy)
            .setContentTitle("🚨 You haven't eaten enough today")
            .setContentText("${eaten.toInt()} kcal logged. Adults need at least ${floor.toInt()}. That's $short kcal short.")
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true).setContentIntent(open).setFullScreenIntent(open, true).build())
    }

    // The siren itself: loops at the phone's alarm volume (not forced to max, so it won't blast a sleeping house).
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stopper = Runnable { stopSiren() }
    fun startSiren(ctx: Context) {
        if (player != null) return
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) return
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(ctx.applicationContext, sirenUri(ctx)); isLooping = true; prepare(); start()
            }
        }.getOrNull()
        // Keep hold of this exact vibrator: Android only lets the same one cancel it.
        vibrator = ctx.applicationContext.getSystemService(Vibrator::class.java)
        runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 300), 0)) }
        handler.removeCallbacks(stopper); handler.postDelayed(stopper, 60_000L)   // never more than a minute
    }
    private var vibrator: Vibrator? = null
    fun stopSiren() {
        handler.removeCallbacks(stopper)
        player?.let { runCatching { it.stop() }; it.release() }; player = null
        vibrator?.let { runCatching { it.cancel() } }; vibrator = null
    }
}

class LowFoodReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val A = LowFoodAlarm
        if (!A.enabled(ctx)) return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                A.scheduleNext(ctx); return
            }
        }
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val s = runCatching { A.status(ctx) }.getOrNull()
                val paused = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)   // a break or feast day: stay quiet
                if (s != null && !paused && s.second < s.first) {
                    val audio = ctx.getSystemService(AudioManager::class.java)
                    if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) { A.snooze(ctx, 10); return@launch }
                    A.show(ctx, s.first, s.second)
                } else ctx.getSystemService(NotificationManager::class.java).cancel(LowFoodAlarm.NOTIF)
                A.scheduleNext(ctx)
            } finally { done.finish() }
        }
    }
}

class LowFoodActivity : ComponentActivity() {
    private var floor = 0.0
    private var eaten = 0.0
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        val test = intent.getBooleanExtra("test", false)
        CoroutineScope(Dispatchers.Main).launch {
            val s = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { LowFoodAlarm.status(this@LowFoodActivity) }.getOrNull() }
            floor = s?.first ?: 1200.0; eaten = s?.second ?: 0.0
            if (!test && s != null && eaten >= floor) { LowFoodAlarm.quietToday(this@LowFoodActivity); finish(); return@launch }
            LowFoodAlarm.startSiren(this@LowFoodActivity)
            setContent { uk.matty77o.leanline.ui.LeanTheme { Screen(test) } }
        }
    }
    override fun onDestroy() { super.onDestroy(); LowFoodAlarm.stopSiren() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) LowFoodAlarm.stopSiren() }

    @Composable
    private fun Screen(test: Boolean) {
        BackHandler { LowFoodAlarm.stopSiren() }
        val short = (floor - eaten).coerceAtLeast(0.0).toInt()
        val red = Color(0xFFB3261E)
        Column(Modifier.fillMaxSize().background(red).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("🚨", fontSize = 72.sp)
            Text(if (test) "Test: you haven't eaten enough today" else "You haven't eaten enough today",
                color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp))
            Text("${eaten.toInt()} kcal", color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
            Text("logged today. Adults need at least ${floor.toInt()} kcal a day without medical supervision. You're $short kcal short.",
                color = Color.White, fontSize = 18.sp, lineHeight = 26.sp, textAlign = TextAlign.Center)
            Text("Eating too little slows weight loss, drains your energy and isn't safe. Have a proper meal or a filling snack before bed.",
                color = Color.White, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            Text("If you use insulin or other diabetes medicine, follow the plan your diabetes team gave you for days you've eaten less.",
                color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(24.dp))
            uk.matty77o.leanline.ui.PillButton(onClick = {
                if (test) LowFoodAlarm.stopSiren() else LowFoodAlarm.quietToday(this@LowFoodActivity)
                startActivity(Intent(this@LowFoodActivity, MainActivity::class.java).putExtra("open", "quick_add")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                finish()
            }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = red),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Log some food", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { if (test) LowFoodAlarm.stopSiren() else LowFoodAlarm.quietToday(this@LowFoodActivity); finish() },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 10.dp)) { Text("I've eaten, I just haven't logged it", textAlign = TextAlign.Center) }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                LowFoodAlarm.stopSiren()
                if (!test) { LowFoodAlarm.snooze(this@LowFoodActivity, 30)
                    getSystemService(NotificationManager::class.java).cancel(LowFoodAlarm.NOTIF) }
                finish()
            }, modifier = Modifier.padding(top = 6.dp)) { Text(if (test) "Close test" else "Remind me in 30 minutes", color = Color.White) }
        }
    }
}
