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
import kotlinx.coroutines.launch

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

/**
 * Lemy's voice. Two kinds:
 *  - Natural (needs your Lemy Worker): a real-sounding AI voice (Deepgram Aura 2 on Cloudflare Workers AI). Each line is
 *    made once and kept on the phone, so repeated lines are instant and free.
 *  - Phone: the best-quality English voice your phone has (British first), at a natural pitch and speed.
 * If the natural voice can't be reached, the phone voice says it instead. Never on silent or vibrate, or during a call.
 */
object LemyVoice {
    enum class Mode { NATURAL, PHONE }
    /** A few Aura voices that suit a friendly cub, as name to label. */
    val NATURAL_VOICES = listOf("thalia" to "Thalia (bright)", "luna" to "Luna (warm)", "helena" to "Helena (gentle)",
        "aurora" to "Aurora (cheery)", "apollo" to "Apollo (lively)", "orion" to "Orion (calm)")

    private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_sounds", Context.MODE_PRIVATE)
    fun mode(ctx: Context) = if (p(ctx).getString("voice_mode", null) == "PHONE" || !uk.matty77o.leanline.net.FoodPhoto.configured(ctx) ||
        uk.matty77o.leanline.net.FoodPhoto.feature(ctx, "voice") == false) Mode.PHONE else Mode.NATURAL
    fun setMode(ctx: Context, m: Mode) = p(ctx).edit().putString("voice_mode", m.name).apply()
    fun speaker(ctx: Context) = p(ctx).getString("voice_speaker", "thalia")!!
    fun setSpeaker(ctx: Context, s: String) = p(ctx).edit().putString("voice_speaker", s).apply()
    fun phoneVoice(ctx: Context) = p(ctx).getString("phone_voice", null)
    fun setPhoneVoice(ctx: Context, name: String?) { p(ctx).edit().putString("phone_voice", name).apply(); synchronized(this) { chosen = null } }

    private var tts: TextToSpeech? = null
    private var ready = false
    private var chosen: String? = null
    private val queue = ArrayList<String>()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val natural = kotlinx.coroutines.sync.Mutex()

    private fun quiet(ctx: Context): Boolean {
        val audio = ctx.getSystemService(AudioManager::class.java)
        return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    fun say(ctx: Context, text: String, force: Boolean = false) {
        val clean = text.replace(Regex("[\\p{So}\\p{Cn}\\uFE0F\\u200D]"), "").replace("·", ",").replace(Regex("\\s+"), " ").trim()
        if (clean.isBlank() || (!force && quiet(ctx))) return
        val app = ctx.applicationContext
        if (mode(app) == Mode.NATURAL) scope.launch {
            // One line at a time, in order.
            natural.lock()
            try { if (!playNatural(app, clean)) phone(app, clean) } finally { natural.unlock() }
        } else phone(app, clean)
    }

    /** Fetches (or reuses) the AI voice for this line and plays it. False if it couldn't. */
    private suspend fun playNatural(ctx: Context, text: String): Boolean {
        val sp = speaker(ctx)
        val dir = java.io.File(ctx.cacheDir, "lemy_voice").apply { mkdirs() }
        val name = java.security.MessageDigest.getInstance("SHA-256").digest("$sp|$text".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        val f = java.io.File(dir, "$name.mp3")
        if (!f.exists() || f.length() < 200) {
            val bytes = runCatching {
                val conn = java.net.URL(uk.matty77o.leanline.net.FoodPhoto.url(ctx).trimEnd('/') + "/speak").openConnection() as java.net.HttpURLConnection
                try {
                    conn.connectTimeout = 10_000; conn.readTimeout = 20_000; conn.requestMethod = "POST"; conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("x-leanline-key", uk.matty77o.leanline.net.SecureStore.get(ctx, "food_photo_key").orEmpty())
                    conn.outputStream.use { it.write(org.json.JSONObject().put("text", text).put("speaker", sp).toString().toByteArray()) }
                    if (conn.responseCode != 200 || conn.contentType?.startsWith("audio") != true) null else conn.inputStream.use { it.readBytes() }
                } finally { conn.disconnect() }
            }.getOrNull() ?: return false
            f.writeBytes(bytes)
            // Keep the cache small: the newest 300 lines.
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(300)?.forEach { it.delete() }
        } else f.setLastModified(System.currentTimeMillis())
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val mp = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    setDataSource(f.absolutePath); prepare()
                    setOnCompletionListener { it.release(); if (cont.isActive) cont.resumeWith(Result.success(true)) }
                    setOnErrorListener { m, _, _ -> m.release(); if (cont.isActive) cont.resumeWith(Result.success(false)); true }
                    start()
                }
            }.getOrNull()
            if (mp == null) { f.delete(); cont.resumeWith(Result.success(false)) }
        }
    }

    /** The phone's voice list (English), best first, for the settings. */
    fun phoneVoices(): List<android.speech.tts.Voice> = synchronized(this) { tts?.voices?.let(::ranked) ?: emptyList() }

    private fun ranked(all: Collection<android.speech.tts.Voice>) = all
        .filter { it.locale.language == "en" && !it.features.contains("notInstalled") }
        .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == "GB" }.thenByDescending { it.quality }
            .thenBy { it.latency }.thenBy { it.name })

    private fun pickVoice(ctx: Context) {
        val t = tts ?: return
        val all = t.voices ?: return
        val want = phoneVoice(ctx)
        val v = all.firstOrNull { it.name == want } ?: ranked(all).firstOrNull() ?: return
        if (chosen != v.name) { t.voice = v; chosen = v.name }
    }

    private fun phone(ctx: Context, text: String) = synchronized(this) {
        if (ready) { pickVoice(ctx); speak(text); return@synchronized }
        queue += text
        init(ctx)
    }

    /** Starts the phone's speech engine early (for the voice list in settings). */
    fun init(ctx: Context) = synchronized(this) {
        if (tts != null) return@synchronized
        val app = ctx.applicationContext
        tts = TextToSpeech(app) { status ->
            synchronized(this) {
                ready = status == TextToSpeech.SUCCESS
                // A natural pitch and pace: the old high, fast setting made it sound robotic.
                if (ready) tts?.apply { language = Locale.UK; setPitch(1.06f); setSpeechRate(0.97f) }
                if (ready) { pickVoice(app); queue.forEach { speak(it) } }
                queue.clear()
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
