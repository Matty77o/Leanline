package uk.matty77o.leanline.insights

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.matty77o.leanline.engine.LemyStory
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sounds for Lemy's stories, made in code (no recordings): bells, a sparkle, sleigh bells with the first line of
 * Jingle Bells (a traditional tune from 1857), a fanfare and fireworks. Plays through media volume, and starts
 * muted when the phone is on silent or vibrate.
 */
object StorySound {
    private const val RATE = 22050
    private var track: AudioTrack? = null
    private var job: Job? = null
    private val cache = HashMap<LemyStory.Sound, ShortArray>()

    fun startsMuted(ctx: Context): Boolean {
        val pref = ctx.getSharedPreferences("lemy_insights", Context.MODE_PRIVATE)
        if (pref.contains("sound_on")) return !pref.getBoolean("sound_on", true)
        return ctx.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL
    }
    fun remember(ctx: Context, on: Boolean) = ctx.getSharedPreferences("lemy_insights", Context.MODE_PRIVATE).edit().putBoolean("sound_on", on).apply()

    fun play(sound: LemyStory.Sound) {
        if (sound == LemyStory.Sound.NONE) return
        stop()
        job = CoroutineScope(Dispatchers.Default).launch {
            val pcm = synchronized(cache) { cache.getOrPut(sound) { make(sound) } }
            runCatching {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
                t.write(pcm, 0, pcm.size); t.play()
                synchronized(this@StorySound) { track = t }
            }
        }
    }

    fun stop() {
        job?.cancel()
        synchronized(this) { track?.let { runCatching { it.stop(); it.release() } }; track = null }
    }

    // ---------- Synthesis ----------
    private fun buf(sec: Double) = DoubleArray((sec * RATE).toInt())

    /** A bell: a few partials that fade out. */
    private fun bell(out: DoubleArray, at: Double, f: Double, len: Double, vol: Double) {
        val s0 = (at * RATE).toInt(); val n = (len * RATE).toInt()
        val parts = listOf(1.0 to 1.0, 2.0 to 0.45, 3.01 to 0.22, 4.2 to 0.12)
        for (k in 0 until n) {
            val i = s0 + k; if (i >= out.size) break
            val t = k.toDouble() / RATE
            val env = exp(-t * 5.0) * (if (k < 60) k / 60.0 else 1.0)
            var v = 0.0; for ((m, a) in parts) v += a * sin(2 * PI * f * m * t) * exp(-t * m * 1.5)
            out[i] += v * env * vol
        }
    }

    /** Sleigh bells: bright little bursts of filtered noise with a shimmer. */
    private fun jingle(out: DoubleArray, at: Double, vol: Double, r: Random) {
        val s0 = (at * RATE).toInt(); val n = (0.12 * RATE).toInt(); var prev = 0.0
        for (k in 0 until n) {
            val i = s0 + k; if (i >= out.size) break
            val t = k.toDouble() / RATE
            val noise = r.nextDouble(-1.0, 1.0); val hp = noise - prev; prev = noise
            out[i] += (hp * 0.5 + sin(2 * PI * 5200 * t) * 0.3 + sin(2 * PI * 6800 * t) * 0.2) * exp(-t * 35) * vol
        }
    }

    /** A firework: a whistle going up, then a crackling bang. */
    private fun firework(out: DoubleArray, at: Double, vol: Double, r: Random) {
        val up = 0.45; val s0 = (at * RATE).toInt(); var ph = 0.0
        for (k in 0 until (up * RATE).toInt()) {
            val i = s0 + k; if (i >= out.size) break
            val t = k.toDouble() / RATE; val f = 900 + 1500 * t / up; ph += 2 * PI * f / RATE
            out[i] += sin(ph) * 0.12 * vol * (t / up)
        }
        val b0 = s0 + (up * RATE).toInt()
        for (k in 0 until (1.1 * RATE).toInt()) {
            val i = b0 + k; if (i >= out.size) break
            val t = k.toDouble() / RATE
            val crackle = if (r.nextDouble() < 0.02 * exp(-t * 2)) r.nextDouble(-1.0, 1.0) * 0.9 else 0.0
            out[i] += (r.nextDouble(-1.0, 1.0) * exp(-t * 9) * 0.8 + crackle) * vol
        }
    }

    private fun toPcm(d: DoubleArray): ShortArray {
        val peak = d.maxOfOrNull { kotlin.math.abs(it) }?.coerceAtLeast(1e-6) ?: 1.0
        val g = 0.85 / peak
        return ShortArray(d.size) { (d[it] * g * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private fun make(s: LemyStory.Sound): ShortArray {
        val r = Random(7)
        val E5 = 659.25; val G5 = 783.99; val C5 = 523.25; val D5 = 587.33; val C6 = 1046.5; val E6 = 1318.5; val G4 = 392.0
        return when (s) {
            LemyStory.Sound.CHIME -> buf(1.2).also { bell(it, 0.0, E6, 1.2, 0.5); bell(it, 0.09, C6 * 1.5, 1.0, 0.35) }.let(::toPcm)
            LemyStory.Sound.SPARKLE -> buf(1.4).also { o -> listOf(C6, 1318.5, 1568.0, 2093.0).forEachIndexed { n, f -> bell(o, n * 0.07, f, 1.0, 0.4) } }.let(::toPcm)
            LemyStory.Sound.FANFARE -> buf(2.0).also { o ->
                listOf(G4 to 0.0, C5 to 0.14, E5 to 0.28, G5 to 0.42, C6 to 0.62).forEach { (f, t) -> bell(o, t, f, 1.3, 0.6); bell(o, t, f * 2, 1.0, 0.15) }
            }.let(::toPcm)
            LemyStory.Sound.JINGLE -> {
                // First line of Jingle Bells, with sleigh bells on every beat.
                val q = 0.3
                val tune = listOf(E5 to 1.0, E5 to 1.0, E5 to 2.0, E5 to 1.0, E5 to 1.0, E5 to 2.0, E5 to 1.0, G5 to 1.0, C5 to 1.5, D5 to 0.5, E5 to 4.0)
                val total = tune.sumOf { it.second } * q + 1.5
                val o = buf(total); var t = 0.0
                tune.forEach { (f, beats) -> bell(o, t, f, (beats * q + 0.6).coerceAtMost(1.6), 0.55); bell(o, t, f / 2, 0.8, 0.12); t += beats * q }
                var b = 0.0; while (b < total - 1.0) { jingle(o, b, 0.35, r); jingle(o, b + q / 2, 0.2, r); b += q }
                toPcm(o)
            }
            LemyStory.Sound.FIREWORKS -> buf(3.6).also { o -> firework(o, 0.0, 0.8, r); firework(o, 0.7, 0.6, r); firework(o, 1.5, 0.9, r)
                listOf(C6, E6, 1568.0).forEachIndexed { n, f -> bell(o, 2.1 + n * 0.12, f, 1.2, 0.3) } }.let(::toPcm)
            LemyStory.Sound.NONE -> ShortArray(0)
        }
    }
}
