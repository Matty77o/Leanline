package uk.matty77o.leanline.motivate

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.speech.tts.TextToSpeech
import uk.matty77o.leanline.R
import java.util.Locale

/**
 * Plus: Lemy's own notification sound for his reminders (mood check-ins, tips, nudges, sleep, insights, pep talk),
 * and Lemy's voice: he can say reminders, and what he says in the app, out loud.
 *
 * Android fixes a channel's sound once it's made, so each sound gets its own copy of the channel
 * ("<channel>_snd_<sound>"), made from the original. Safety alerts (glucose, the not eaten enough siren,
 * the move alarm) never change.
 */
object LemySounds {
    enum class Sound(val label: String, val res: Int) {
        PHONE("Your phone's sound", 0), CHIRP("Chirp", R.raw.lemy_chirp), BELL("Bell", R.raw.lemy_bell),
        POP("Pop", R.raw.lemy_pop), MARIMBA("Marimba", R.raw.lemy_marimba), PURR("Purr", R.raw.lemy_purr)
    }

    private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_sounds", Context.MODE_PRIVATE)
    private fun plus() = runCatching { uk.matty77o.leanline.plus.Plus.active.value }.getOrDefault(false)

    fun sound(ctx: Context): Sound = Sound.entries.firstOrNull { it.name == p(ctx).getString("sound", null) } ?: Sound.PHONE
    fun setSound(ctx: Context, s: Sound) = p(ctx).edit().putString("sound", s.name).apply()
    fun voiceReminders(ctx: Context) = p(ctx).getBoolean("voice_reminders", false)
    fun setVoiceReminders(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("voice_reminders", on).apply()
    fun voiceInApp(ctx: Context) = p(ctx).getBoolean("voice_app", false)
    fun setVoiceInApp(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("voice_app", on).apply()

    fun uri(ctx: Context, s: Sound): Uri = Uri.parse("android.resource://${ctx.packageName}/${s.res}")

    /** The channel id to post on: the original, or its copy with Lemy's sound when Plus has one picked. */
    fun channel(ctx: Context, base: String): String {
        val s = sound(ctx)
        if (!plus() || s == Sound.PHONE) return base
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val orig = nm.getNotificationChannel(base) ?: return base
        val id = "${base}_snd_${s.name.lowercase()}"
        if (nm.getNotificationChannel(id) == null) {
            // Tidy away copies made for other sounds.
            nm.notificationChannels.filter { it.id.startsWith("${base}_snd_") && it.id != id }.forEach { nm.deleteNotificationChannel(it.id) }
            nm.createNotificationChannel(NotificationChannel(id, orig.name, orig.importance).apply {
                description = orig.description
                setSound(uri(ctx, s), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(orig.shouldVibrate()); orig.vibrationPattern?.let { vibrationPattern = it }
                setShowBadge(orig.canShowBadge())
            })
        }
        return id
    }

    /** Posts a Lemy reminder, and says it out loud if that's switched on. */
    fun post(ctx: Context, nm: NotificationManager, id: Int, n: Notification) {
        nm.notify(id, n)
        if (plus() && voiceReminders(ctx)) {
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            LemyVoice.say(ctx, listOf(title.substringAfter(": ", title), text).filter { it.isNotBlank() }.joinToString(". "))
        }
    }

    /** A quick listen in settings. */
    fun preview(ctx: Context, s: Sound) {
        if (s == Sound.PHONE) return
        runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                setDataSource(ctx.applicationContext, uri(ctx, s)); setOnCompletionListener { it.release() }; prepare(); start()
            }
        }
    }
}

/** Lemy's voice: the phone's own text-to-speech, a little higher and quicker so it sounds like a cub. Never on silent or vibrate. */
object LemyVoice {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val queue = ArrayList<String>()

    fun say(ctx: Context, text: String) {
        if (text.isBlank()) return
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) return
        val clean = text.replace(Regex("[\\p{So}\\p{Cn}\\uFE0F\\u200D]"), "").replace("·", ",").trim()
        synchronized(this) {
            if (ready) { speak(clean); return }
            queue += clean
            if (tts == null) tts = TextToSpeech(ctx.applicationContext) { status ->
                synchronized(this) {
                    ready = status == TextToSpeech.SUCCESS
                    if (ready) tts?.apply { language = Locale.UK; setPitch(1.35f); setSpeechRate(1.05f) }
                    if (ready) queue.forEach { speak(it) }
                    queue.clear()
                }
            }
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, android.os.Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_NOTIFICATION)
        }, "lemy-${text.hashCode()}")
    }

    fun stop() = synchronized(this) { tts?.stop() }
}
