package uk.matty77o.leanline.lemy

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.plus.Plus

/**
 * Plus: your own Lemy on the home screen. Android won't let an app redraw or rename its real icon, so this is a
 * home-screen shortcut that opens the app, drawn as your Lemy (fur, eyes, hat and glasses) in today's calorie ring and
 * labelled with the name you've given them. It's redrawn when you change either, and when the ring moves on.
 */
object HomeLemy {
    private const val ID = "home_lemy"
    private const val SIZE = 432 // 108dp adaptive icon at 4x

    fun supported(ctx: Context) = runCatching { ShortcutManagerCompat.isRequestPinShortcutSupported(ctx) }.getOrDefault(false)

    /**
     * Lemy's head inside today's calorie ring (the same quarter steps as the app icon). Lemy's eyes follow the tip of
     * the ring and the face goes with it: content at the start of the day, chuffed when it's full, worried when it's over.
     */
    fun icon(look: LemyLook, state: String = "p0"): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, SIZE.toFloat(), intArrayOf(Color.rgb(255, 232, 190), Color.rgb(255, 196, 136)), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), bg)
        // Ring: centre of the icon, inside the launcher's safe zone
        val mid = SIZE / 2f; val r = 120f
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 24f; strokeCap = Paint.Cap.ROUND }
        ring.color = Color.rgb(246, 214, 164); c.drawCircle(mid, mid, r, ring)
        val frac = when (state) { "p25" -> 0.25f; "p50" -> 0.5f; "p75" -> 0.75f; "p100", "over" -> 1f; else -> 0f }
        ring.color = if (state == "over") Color.rgb(232, 120, 54) else Color.rgb(35, 178, 109)
        val box = android.graphics.RectF(mid - r, mid - r, mid + r, mid + r)
        if (frac >= 1f) c.drawCircle(mid, mid, r, ring) else if (frac > 0f) c.drawArc(box, -90f, 360f * frac, false, ring)
        // Eyes on the tip of the ring (straight up at the start of the day and when it's full)
        val tip = if (frac >= 1f) 0f else frac
        val a = (-Math.PI / 2 + 2 * Math.PI * tip)
        val mood = when (state) { "over" -> Mood.WORRIED; "p0", "p75" -> Mood.PROUD; else -> Mood.HAPPY }
        val s = 2.05f
        c.save(); c.translate(mid - 50f * s, mid + 6f - 40f * s); c.scale(s, s)
        LemyArt.draw(c, LemyArt.Pose(mood = mood, item = look.wear, faceItem = look.face, headOnly = true, look = look, time = 1.2f,
            wideEyes = true, lookX = kotlin.math.cos(a).toFloat(), lookY = kotlin.math.sin(a).toFloat()))
        c.restore()
        return bmp
    }

    private fun state(ctx: Context) = ctx.getSharedPreferences("live_icon", Context.MODE_PRIVATE).getString("current", "p0") ?: "p0"

    private fun info(ctx: Context, look: LemyLook): ShortcutInfoCompat {
        val open = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return ShortcutInfoCompat.Builder(ctx, ID).setShortLabel(look.name).setLongLabel(look.name)
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon(look, state(ctx)))).setIntent(open).build()
    }

    /** Asks the launcher to add your Lemy. False if Plus isn't active or the launcher can't. */
    fun pin(ctx: Context): Boolean {
        if (!Plus.active.value || !supported(ctx)) return false
        return runCatching { ShortcutManagerCompat.requestPinShortcut(ctx, info(ctx, LemyLook.current), null) }.getOrDefault(false)
    }

    fun isPinned(ctx: Context) = runCatching {
        ShortcutManagerCompat.getShortcuts(ctx, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id == ID } }.getOrDefault(false)

    /** Redraws the home-screen Lemy after a new outfit or name. Does nothing if it isn't on the home screen. */
    fun refresh(ctx: Context) {
        if (!Plus.active.value) return
        runCatching { if (isPinned(ctx)) ShortcutManagerCompat.updateShortcuts(ctx, listOf(info(ctx, LemyLook.current))) }
    }
}
