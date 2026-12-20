package uk.matty77o.leanline.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Plays Spotify during Lemy's exercises: it resumes whatever you last played (so your queue carries on), and pauses
 * it again when the exercise ends. If Spotify was already playing, it's left alone and not paused afterwards.
 * Uses Android's media controls only; nothing is sent to Spotify's servers and no Spotify account is linked.
 */
object WorkoutMusic {
    const val SPOTIFY = "com.spotify.music"
    private const val P = "workout_music"
    private var startedByUs = false
    /** Screens using it right now (a routine with the camera on asks twice): only the first starts, only the last stops. */
    private var users = 0

    fun enabled(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(SPOTIFY, 0); true }.getOrDefault(false)

    /** Spotify's media session, readable through Leanline's notification access (the same access CamAPS FX reading uses). */
    private fun spotify(ctx: Context): MediaController? = runCatching {
        ctx.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(ctx, uk.matty77o.leanline.glucose.CamApsListener::class.java))
            .firstOrNull { it.packageName == SPOTIFY }
    }.getOrNull()

    private fun key(ctx: Context, code: Int) {
        val now = SystemClock.uptimeMillis()
        listOf(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0), KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0)).forEach { e ->
            runCatching { ctx.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY).putExtra(Intent.EXTRA_KEY_EVENT, e)) }
        }
    }

    fun start(ctx: Context) {
        users++
        if (users > 1) return
        startedByUs = false
        if (!enabled(ctx) || !installed(ctx)) return
        val c = spotify(ctx)
        if (c?.playbackState?.state == PlaybackState.STATE_PLAYING) return     // already playing: leave it
        if (c != null) runCatching { c.transportControls.play() }.onFailure { key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY) }
        else {
            // Spotify isn't open: its media button resumes the last song and queue.
            key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
        }
        startedByUs = true
    }

    fun stop(ctx: Context) {
        users = (users - 1).coerceAtLeast(0)
        if (users > 0 || !startedByUs) return
        startedByUs = false
        val c = spotify(ctx)
        if (c != null) runCatching { c.transportControls.pause() }.onFailure { key(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE) }
        else key(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
    }

    /** Whether Leanline can see Spotify's player (needs notification access) to check if it's already playing. */
    fun canSeePlayer(ctx: Context) = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
}
