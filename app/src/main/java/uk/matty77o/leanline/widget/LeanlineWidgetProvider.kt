package uk.matty77o.leanline.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.WaterRepo
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import java.util.Locale

/**
 * Home-screen widget. Small (2x2): calories-left ring with Lemy. Medium (4x2 and up): plus protein, drinks and steps,
 * a line from Lemy, and buttons for +250 ml, snapping a meal and adding food. Follows light/dark mode.
 * No glucose is shown on the home screen, for privacy.
 */
class LeanlineWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) = refresh(context)

    companion object {
        const val ACTION_WATER = "uk.matty77o.leanline.WIDGET_WATER"

        fun refresh(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, LeanlineWidgetProvider::class.java))
                if (ids.isEmpty()) return@launch
                val dao = LeanDb.get(app).dao()
                val today = Dates.today()
                val logs = dao.logsRange(today, today)
                val day = dao.dayNow(today)
                val lemy = app.getSharedPreferences("lemy", Context.MODE_PRIVATE)
                val s = WidgetMetrics.State(
                    eaten = logs.sumOf { it.kcal }, target = lemy.getFloat("kcal_target", 0f).toDouble(),
                    protein = logs.sumOf { it.protein }, proteinTarget = lemy.getFloat("protein_target", 0f).toDouble(),
                    waterMl = day?.totalWaterMl ?: 0, waterTarget = lemy.getInt("water_target", 2000),
                    steps = day?.steps, minute = Dates.nowMinute()).let { st ->
                        // Whatever's in the big ring on Today is what the widget's ring shows too.
                        val focus = runCatching { uk.matty77o.leanline.engine.TodayRings.Metric.valueOf(lemy.getString("focus", "CALORIES")!!) }.getOrDefault(uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES)
                        val (fv, ft) = when (focus) {
                            uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> logs.sumOf { it.carbs } to lemy.getFloat("carbs_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> logs.sumOf { it.sugars } to lemy.getFloat("sugars_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> logs.sumOf { it.fat } to lemy.getFloat("fat_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> logs.sumOf { it.satFat } to lemy.getFloat("satfat_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> logs.sumOf { it.salt } to lemy.getFloat("salt_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> logs.sumOf { it.protein } to lemy.getFloat("protein_target", 0f)
                            uk.matty77o.leanline.engine.TodayRings.Metric.FIBRE -> logs.sumOf { it.fibre } to lemy.getFloat("fibre_target", 0f)
                            else -> null to 0f }
                        if (fv == null) st else st.copy(focusLabel = focus.label, focusValue = fv, focusTarget = ft.toDouble(), focusIsLimit = focus.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT)
                    }
                val night = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val ring = ringBitmap(s, night)
                val face = withContext(Dispatchers.Main) { runCatching { lemyBitmap(app, WidgetMetrics.mood(s)) }.getOrNull() }
                ids.forEach { id ->
                    val small = build(app, R.layout.leanline_widget_small, s, ring, face, id)
                    val medium = build(app, R.layout.leanline_widget, s, ring, face, id)
                    val views = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(SizeF(100f, 100f) to small, SizeF(220f, 100f) to medium))
                    else {
                        val w = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                        if (w < 200) small else medium
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }

        private fun build(app: Context, layout: Int, s: WidgetMetrics.State, ring: Bitmap, face: Bitmap?, id: Int): RemoteViews {
            val v = RemoteViews(app.packageName, layout)
            v.setImageViewBitmap(R.id.widget_ring, ring)
            if (face != null) { v.setImageViewBitmap(R.id.widget_lemy_img, face); v.setViewVisibility(R.id.widget_lemy_img, View.VISIBLE); v.setViewVisibility(R.id.widget_lemy, View.GONE) }
            val (big, label) = WidgetMetrics.ringText(s)
            v.setTextViewText(R.id.widget_left, big)
            v.setTextViewText(R.id.widget_left_label, label)
            val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.widget_root, open)
            if (layout == R.layout.leanline_widget) {
                v.setTextViewText(R.id.widget_say, WidgetMetrics.line(s))
                v.setTextViewText(R.id.widget_stats, WidgetMetrics.stats(s))
                v.setOnClickPendingIntent(R.id.widget_water, PendingIntent.getBroadcast(app, 10 + id,
                    Intent(app, WidgetActionReceiver::class.java).setAction(ACTION_WATER), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                v.setOnClickPendingIntent(R.id.widget_photo, PendingIntent.getActivity(app, 20 + id,
                    Intent(app, uk.matty77o.leanline.ui.screens.PhotoMealActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                v.setOnClickPendingIntent(R.id.widget_log, PendingIntent.getActivity(app, 30 + id,
                    Intent(app, MainActivity::class.java).putExtra("open", "quick_add").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            return v
        }

        /** The calories ring: blue while there's room, orange when close, red when over. */
        private fun ringBitmap(s: WidgetMetrics.State, night: Boolean): Bitmap {
            val px = 300
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val stroke = 26f
            val r = RectF(stroke, stroke, px - stroke, px - stroke)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = if (night) 0xFF333333.toInt() else 0xFFE6E6E6.toInt() }
            c.drawArc(r, 0f, 360f, false, track)
            val f = WidgetMetrics.fraction(s)
            val over = WidgetMetrics.ringValue(s).let { (v, t) -> s.focusIsLimit && t > 0 && v > t }
            val col = when { over -> 0xFFE24B4A; s.focusIsLimit && f > 0.85f -> 0xFFEF9F27; else -> 0xFF2C7CF6 }.toInt()
            c.drawArc(r, -90f, 360f * f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; color = col })
            return b
        }

        /** Lemy, drawn once into a picture for the widget, with a mood to match the day. */
        private fun lemyBitmap(ctx: Context, mood: Mood): Bitmap {
            val px = (64 * ctx.resources.displayMetrics.density).toInt()
            val v = LemyView(ctx).apply { cave = false; this.mood = mood; showInstantly() }
            val spec = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
            v.measure(spec, spec); v.layout(0, 0, px, px)
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            return b
        }
    }
}

/** The widget's +250 ml button. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != LeanlineWidgetProvider.ACTION_WATER) return
        val r = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WaterRepo.add(LeanDb.get(ctx), Dates.today(), 250, ctx = ctx)
                LeanlineWidgetProvider.refresh(ctx)
            } finally { r.finish() }
        }
    }
}
