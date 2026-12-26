package uk.matty77o.leanline.lemy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * "Show off my Lemy": a looping animated GIF of your Lemy (look, outfit and name) hopping, waving and blowing hearts,
 * on a little card. Drawn frame by frame with [LemyArt] and saved with the small GIF encoder below.
 */
object LemyGif {
    const val SIZE = 400
    const val FRAMES = 36
    const val FRAME_MS = 60

    /** One frame of the loop, p = 0..1. */
    fun frame(look: LemyLook, item: LemyItem, p: Float, size: Int = SIZE): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = size / 400f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Card: warm gradient, rounded, with a soft floor
        paint.shader = LinearGradient(0f, 0f, 0f, size.toFloat(), intArrayOf(Color.rgb(255, 226, 178), Color.rgb(255, 196, 140)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint); paint.shader = null
        paint.color = Color.argb(60, 255, 255, 255)
        for (i in 0 until 6) {
            // Drifting bubbles in the background
            val x = ((i * 67 + p * 400 * (if (i % 2 == 0) 1 else -1)) % 400 + 400) % 400
            c.drawCircle(x * s, (60 + i * 52) * s, (10 + i * 3) * s, paint)
        }
        paint.color = Color.argb(70, 160, 90, 30)
        c.drawOval(RectF(90 * s, 330 * s, 310 * s, 352 * s), paint)
        // Name across the top
        paint.color = Color.rgb(92, 48, 18); paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); paint.textSize = 30 * s
        c.drawText(look.name, 200 * s, 40 * s, paint)
        paint.typeface = Typeface.DEFAULT; paint.textSize = 14 * s; paint.color = Color.argb(160, 92, 48, 18)
        c.drawText("Made with Leanline", 200 * s, 384 * s, paint)

        // Lemy: two hops, a wave, a blink, a cheeky wink at the end
        val tau = 2 * PI.toFloat()
        val pose = LemyArt.Pose(
            mood = if (p < 0.72f) Mood.HAPPY else Mood.CHEEKY, item = item, bodyItem = look.body, neckItem = look.neck, look = look,
            faceItem = look.face, backItem = look.back, handItem = look.hand, feetItem = look.feet,
            bounce = -abs(sin(p * tau * 2)) * 7f, stretch = 1f + 0.05f * sin(p * tau * 4),
            headTilt = sin(p * tau) * 5f, tailWag = sin(p * tau * 3) * 14f,
            wave = if (p in 0.1f..0.6f) 1f else 0f, waveSwing = sin(p * tau * 5) * 24f,
            blink = if (p in 0.62f..0.66f) 1f else 0f, time = p * 2f)
        c.save()
        val art = 246 * s / 100f
        c.translate(200 * s - 50 * art, 104 * s); c.scale(art, art)
        LemyArt.draw(c, pose)
        // Hearts floating up
        val heart = Path().apply { moveTo(0f, 3f); cubicTo(-7f, -2f, -4f, -8f, 0f, -4f); cubicTo(4f, -8f, 7f, -2f, 0f, 3f); close() }
        for (i in 0 until 3) {
            val k = (p + i / 3f) % 1f
            paint.color = Color.rgb(255, 77, 120); paint.alpha = ((1f - k) * 230).toInt()
            c.save(); c.translate(18f + i * 32f + sin(k * 9f) * 4f, 40f - k * 50f); c.scale(1.1f, 1.1f); c.drawPath(heart, paint); c.restore()
        }
        c.restore()
        return bmp
    }

    /** The whole loop as GIF bytes. */
    fun render(look: LemyLook = LemyLook.current, item: LemyItem = LemySeason.outfit()): ByteArray {
        val frames = (0 until FRAMES).map { frame(look, item, it / FRAMES.toFloat()) }
        val out = ByteArrayOutputStream()
        GifEncoder(out, SIZE, SIZE).apply { frames.forEach { addFrame(it, FRAME_MS) }; finish() }
        frames.forEach { it.recycle() }
        return out.toByteArray()
    }
}

/**
 * A small animated-GIF encoder: one shared 256-colour palette (the most used colours across all frames,
 * 5 bits per channel), nearest-colour mapping, LZW compression, looping forever.
 */
class GifEncoder(private val out: OutputStream, private val w: Int, private val h: Int) {
    private val frames = ArrayList<Pair<IntArray, Int>>()
    fun addFrame(b: Bitmap, delayMs: Int) {
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); frames += px to delayMs
    }

    fun finish() {
        // Palette: the 256 most common 15-bit colours
        val counts = IntArray(32768)
        for ((px, _) in frames) for (c in px) counts[key(c)]++
        val top = counts.indices.filter { counts[it] > 0 }.sortedByDescending { counts[it] }.take(256)
        val pal = IntArray(256) { i -> top.getOrNull(i)?.let { k -> Color.rgb(((k shr 10) and 31) * 255 / 31, ((k shr 5) and 31) * 255 / 31, (k and 31) * 255 / 31) } ?: 0 }
        val n = top.size.coerceAtLeast(2)
        val map = IntArray(32768) { -1 }
        fun index(c: Int): Int {
            val k = key(c); if (map[k] >= 0) return map[k]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            var best = 0; var bd = Int.MAX_VALUE
            for (i in 0 until n) { val q = pal[i]; val dr = Color.red(q) - r; val dg = Color.green(q) - g; val db = Color.blue(q) - b
                val d = dr * dr * 3 + dg * dg * 4 + db * db * 2; if (d < bd) { bd = d; best = i } }
            map[k] = best; return best
        }
        // Header, screen, palette, loop forever
        out.write("GIF89a".toByteArray())
        short(w); short(h); out.write(0xF7); out.write(0); out.write(0)
        for (c in pal) { out.write(Color.red(c)); out.write(Color.green(c)); out.write(Color.blue(c)) }
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11)); out.write("NETSCAPE2.0".toByteArray()); out.write(byteArrayOf(3, 1, 0, 0, 0))
        for ((px, delay) in frames) {
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0)); short(delay / 10); out.write(0); out.write(0)
            out.write(0x2C); short(0); short(0); short(w); short(h); out.write(0)
            val idx = ByteArray(px.size) { i -> index(px[i]).toByte() }
            lzw(idx)
        }
        out.write(0x3B); out.flush()
    }

    private fun key(c: Int) = ((Color.red(c) shr 3) shl 10) or ((Color.green(c) shr 3) shl 5) or (Color.blue(c) shr 3)
    private fun short(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }

    /** LZW with 8-bit minimum code size, written in 255-byte sub-blocks. */
    private fun lzw(data: ByteArray) {
        val minSize = 8; out.write(minSize)
        val clear = 1 shl minSize; val eoi = clear + 1
        val block = ByteArrayOutputStream()
        var bitBuf = 0; var bitCount = 0
        var codeSize = minSize + 1
        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount); bitCount += codeSize
            while (bitCount >= 8) { block.write(bitBuf and 0xFF); bitBuf = bitBuf ushr 8; bitCount -= 8 }
        }
        val dict = HashMap<Int, Int>(8192)
        var next = eoi + 1
        emit(clear)
        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val k = data[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = dict[key]
            if (found != null) { prefix = found; continue }
            emit(prefix)
            if (next < 4096) {
                dict[key] = next++
                if (next > (1 shl codeSize) && codeSize < 12) codeSize++
            } else {
                emit(clear); dict.clear(); next = eoi + 1; codeSize = minSize + 1
            }
            prefix = k
        }
        emit(prefix); emit(eoi)
        if (bitCount > 0) block.write(bitBuf and 0xFF)
        val bytes = block.toByteArray()
        var off = 0
        while (off < bytes.size) { val len = minOf(255, bytes.size - off); out.write(len); out.write(bytes, off, len); off += len }
        out.write(0)
    }
}
