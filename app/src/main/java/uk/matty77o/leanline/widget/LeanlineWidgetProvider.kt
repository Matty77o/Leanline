package uk.matty77o.leanline.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb

class LeanlineWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
    }

    companion object {
        fun refresh(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, LeanlineWidgetProvider::class.java))
                if (ids.isEmpty()) return@launch
                val dao = LeanDb.get(app).dao()
                val today = Dates.today()
                val profile = dao.profileNow()
                val weights = dao.allWeights().sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
                val current = weights.lastOrNull()?.kg
                val eaten = dao.logsRange(today, today).sumOf { it.kcal }
                val steps = dao.dayNow(today)?.steps
                val start = profile?.startWeightKg
                val target = profile?.targetWeightKg ?: 70.0
                val progress = if (start != null && start > target && current != null)
                    (((start - current) / (start - target)) * 100).toInt().coerceIn(0, 100) else 0
                ids.forEach { id ->
                    val views = RemoteViews(app.packageName, R.layout.leanline_widget)
                    views.setTextViewText(R.id.widget_weight, current?.let { String.format(java.util.Locale.UK, "%.1f kg", it) } ?: "Add your first weigh-in")
                    views.setTextViewText(R.id.widget_goal, String.format(java.util.Locale.UK, "Goal %.1f kg", target))
                    views.setTextViewText(R.id.widget_calories, String.format(java.util.Locale.UK, "%.0f kcal logged today", eaten))
                    views.setTextViewText(R.id.widget_steps, steps?.let { String.format(java.util.Locale.UK, "%,d steps today", it) } ?: "Steps not recorded today")
                    views.setProgressBar(R.id.widget_progress, 100, progress, false)
                    views.setTextViewText(R.id.widget_progress_label, if (start != null && current != null) "$progress% of weight journey" else "Your weight-loss journey")
                    val intent = Intent(app, MainActivity::class.java)
                    val pending = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    views.setOnClickPendingIntent(R.id.widget_root, pending)
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }
}
