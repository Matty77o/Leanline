package uk.matty77o.leanline.companion

import android.app.AppOpsManager
import android.app.Service
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import uk.matty77o.leanline.R
import kotlin.math.abs

/**
 * A draggable cave entrance which only opens over the selected UK food-shopping apps.
 * Foreground-app detection uses Android Usage Access; no screen contents are read here.
 */
class LeanCompanionOverlayService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var cave: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var visiblePackage: String? = null
    private var lastForegroundPackage: String? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var downX = 0
    private var downY = 0
    private var dragged = false

    private val allowedPackages = setOf(
        "com.sainsburys.gol",
        "uk.co.sainsburys.groceries",
        "com.deliveroo.orderapp",
        "com.justeat.app.uk",
        "com.ubercab.eats"
    )

    private val monitor = object : Runnable {
        override fun run() {
            if (!LeanOverlayPrefs.enabled(this@LeanCompanionOverlayService) ||
                !Settings.canDrawOverlays(this@LeanCompanionOverlayService) ||
                !hasUsageAccess()) {
                hideCave()
                handler.postDelayed(this, 1800L)
                return
            }
            val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            val foreground = if (keyguard.isKeyguardLocked) null else foregroundPackage()
            if (foreground != visiblePackage) {
                visiblePackage = foreground
                if (foreground in allowedPackages) showCave() else hideCave()
            }
            handler.postDelayed(this, 900L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            LeanOverlayPrefs.setEnabled(this, false)
            handler.removeCallbacks(monitor)
            hideCave()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this) || !hasUsageAccess()) {
            hideCave()
            stopSelf()
            return START_NOT_STICKY
        }
        LeanOverlayPrefs.setEnabled(this, true)
        handler.removeCallbacks(monitor)
        handler.post(monitor)
        return START_STICKY
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun foregroundPackage(): String? {
        val manager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = manager.queryEvents(end - 15_000L, end)
        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val foreground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (foreground && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPackage = event.packageName
            }
        }
        if (latestPackage != null) lastForegroundPackage = latestPackage
        return latestPackage ?: lastForegroundPackage
    }

    private fun showCave() {
        if (cave != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = FrameLayout(this)
        val caveImage = ImageView(this).apply {
            setImageResource(R.drawable.lean_cave)
            contentDescription = "Lean's cave entrance"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val mascot = ImageView(this).apply {
            setImageResource(R.drawable.lean_mascot)
            contentDescription = "Lean the Leopard. Drag to move."
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(caveImage, FrameLayout.LayoutParams(dp(82), dp(82), Gravity.CENTER))
        root.addView(mascot, FrameLayout.LayoutParams(dp(51), dp(58), Gravity.CENTER))
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
        val saved = getSharedPreferences(PREFS, MODE_PRIVATE)
        val lp = WindowManager.LayoutParams(
            dp(86), dp(86), windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = saved.getInt("x", dp(14)).coerceAtLeast(0)
            y = saved.getInt("y", dp(210)).coerceAtLeast(0)
        }
        root.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    downX = lp.x; downY = lp.y; dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) dragged = true
                    if (dragged) {
                        lp.x = (downX + dx).coerceAtLeast(0)
                        lp.y = (downY + dy).coerceAtLeast(0)
                        runCatching { windowManager?.updateViewLayout(view, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        saved.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
                    } else {
                        // The user tapped Lean while a permitted shopping app was visible:
                        // perform exactly one on-device accessibility scan, then show its review.
                        LeanScreenReaderService.scanPageAndOcr(this) {
                            packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                launch.putExtra("lean_open_scan_review", true)
                                startActivity(launch)
                            }
                        }
                    }
                    true
                }
                else -> true
            }
        }
        windowManager?.addView(root, lp)
        cave = root
        params = lp
        // The leopard peeks out of the cave instead of popping onto the screen.
        mascot.alpha = 0f
        mascot.translationY = dp(25).toFloat()
        mascot.scaleX = .72f
        mascot.scaleY = .72f
        mascot.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(520L).start()
    }

    private fun hideCave() {
        val current = cave ?: return
        current.animate().alpha(0f).setDuration(160L).withEndAction {
            runCatching { windowManager?.removeView(current) }
            if (cave === current) cave = null
            params = null
        }.start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacks(monitor)
        cave?.let { view -> runCatching { windowManager?.removeView(view) } }
        cave = null
        params = null
        windowManager = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW = "uk.matty77o.leanline.companion.SHOW_OVERLAY"
        const val ACTION_HIDE = "uk.matty77o.leanline.companion.HIDE_OVERLAY"
        private const val PREFS = "lean_overlay_position"
    }
}

object LeanOverlayPrefs {
    private const val PREFS = "lean_overlay_position"
    fun enabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false)
    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply()
    }
}
