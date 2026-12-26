package uk.matty77o.leanline.lemy

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/** The "Ask ${uk.matty77o.leanline.lemy.LemyName.value}" notification that sits quietly in the tray. Tap it and Lemy pops out over whatever you're doing. */
object AskLemy {
    private const val CHANNEL = "ask_lemy_v1"
    private const val ID = 7601
    private fun p(ctx: Context) = ctx.getSharedPreferences("ask_lemy", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("on", on).apply(); if (on) post(ctx) else cancel(ctx) }

    fun post(ctx: Context) {
        if (!enabled(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ask ${uk.matty77o.leanline.lemy.LemyName.value}", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Stays in the notification tray so ${uk.matty77o.leanline.lemy.LemyName.value}'s one tap away when a craving hits"; setShowBadge(false) })
        val open = PendingIntent.getActivity(ctx, ID, Intent(ctx, AskLemyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(ID, NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
                .setContentTitle("Ask ${uk.matty77o.leanline.lemy.LemyName.value}").setContentText("Fancy a snack? Tap and I'll come out of my cave.")
                .setColor(0xFFCD781E.toInt()).setOngoing(true).setSilent(true).setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW).setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(open).build())
        }
    }
    fun cancel(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID)
}

class AskLemyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = AskLemy.post(ctx)
}
