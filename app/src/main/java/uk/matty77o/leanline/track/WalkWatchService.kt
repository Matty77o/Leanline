package uk.matty77o.leanline.track

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import uk.matty77o.leanline.R

/**
 * "Ready for walks": a quiet, always-on notification while automatic walk tracking is on, like LibreLink or Juggluco.
 * It doesn't use GPS or do any work by itself. It just keeps Lemy allowed to run, so when the phone notices you
 * walking away from home, the GPS walk can start straight away instead of Android blocking it.
 */
class WalkWatchService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || !AutoWalkDetection.enabled(this)) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ready for walks", NotificationManager.IMPORTANCE_MIN).apply {
                description = "A quiet notification that keeps automatic walk tracking ready"; setShowBadge(false)
            })
        val open = PendingIntent.getActivity(this, 714, Intent(this, uk.matty77o.leanline.MainActivity::class.java).putExtra("open", "track")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_lemy)
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value} is ready for your next walk")
            .setContentText("Walks away from home are tracked automatically. No GPS until you're out.")
            .setOngoing(true).setSilent(true).setPriority(NotificationCompat.PRIORITY_MIN).setContentIntent(open).build()
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(NOTIF, n)
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    companion object {
        const val CHANNEL = "walk_ready"
        private const val NOTIF = 7130
        private const val STOP = "stop"
        private fun p(ctx: Context) = ctx.getSharedPreferences("private_walk_detection", Context.MODE_PRIVATE)
        /** On by default with automatic walk tracking; can be switched off in Battery and background. */
        fun wanted(ctx: Context) = p(ctx).getBoolean("keep_ready", true)
        fun setWanted(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("keep_ready", on).apply(); if (on) start(ctx) else stop(ctx) }

        fun start(ctx: Context) {
            if (!AutoWalkDetection.enabled(ctx) || !wanted(ctx)) return
            runCatching {
                val i = Intent(ctx, WalkWatchService::class.java)
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            }
        }
        fun stop(ctx: Context) { runCatching { ctx.startService(Intent(ctx, WalkWatchService::class.java).setAction(STOP)) } }
    }
}
