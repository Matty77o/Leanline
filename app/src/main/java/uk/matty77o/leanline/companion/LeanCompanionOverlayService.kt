package uk.matty77o.leanline.companion

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import uk.matty77o.leanline.R

class LeanCompanionOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var mascot: ImageView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (mascot == null) showMascot()
        return START_STICKY
    }

    private fun showMascot() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.lean_mascot)
            contentDescription = "Lean the Leopard. Tap to open Leanline."
            setPadding(10, 10, 10, 10)
            setOnClickListener {
                packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    startActivity(launch)
                }
            }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            dp(64), dp(64), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(180)
        }
        windowManager?.addView(icon, params)
        mascot = icon
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        mascot?.let { view -> runCatching { windowManager?.removeView(view) } }
        mascot = null
        windowManager = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW = "uk.matty77o.leanline.companion.SHOW_OVERLAY"
        const val ACTION_HIDE = "uk.matty77o.leanline.companion.HIDE_OVERLAY"
    }
}
