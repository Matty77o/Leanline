package uk.matty77o.leanline.body

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import uk.matty77o.leanline.engine.PhotoFeedback
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Reads a progress photo on the phone: body outline, pose, framing and light. Call off the main thread. */
object PhotoAnalyser {
    fun load(file: File, maxSide: Int = 900): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > maxSide * 2) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rot = runCatching { ExifInterface(file.path).rotationDegrees }.getOrDefault(0)
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        val m = Matrix().apply { if (scale < 1f) postScale(scale, scale); if (rot != 0) postRotate(rot.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    fun analyse(ctx: Context, file: File, side: Boolean, epochDay: Long): PhotoFeedback.Metrics? {
        val bmp = load(file) ?: return null
        val image = InputImage.fromBitmap(bmp, 0)
        val w = bmp.width; val h = bmp.height
        // Light: average brightness over a grid of points.
        var sum = 0.0; var n = 0
        for (y in 0 until h step 12) for (x in 0 until w step 12) {
            val c = bmp.getPixel(x, y); sum += (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0; n++
        }
        val brightness = if (n > 0) sum / n else null

        val poseDetector = PoseDetection.getClient(AccuratePoseDetectorOptions.Builder().setDetectorMode(AccuratePoseDetectorOptions.SINGLE_IMAGE_MODE).build())
        val pose = runCatching { Tasks.await(poseDetector.process(image)) }.getOrNull()
        poseDetector.close()
        fun lm(t: Int) = pose?.getPoseLandmark(t)?.takeIf { it.inFrameLikelihood >= 0.6f }?.position
        val ls = lm(PoseLandmark.LEFT_SHOULDER); val rs = lm(PoseLandmark.RIGHT_SHOULDER)
        val lh = lm(PoseLandmark.LEFT_HIP); val rh = lm(PoseLandmark.RIGHT_HIP)
        val la = lm(PoseLandmark.LEFT_ANKLE); val ra = lm(PoseLandmark.RIGHT_ANKLE)
        val lw = lm(PoseLandmark.LEFT_WRIST); val rw = lm(PoseLandmark.RIGHT_WRIST)
        val nose = lm(PoseLandmark.NOSE)
        if (ls == null || rs == null || lh == null || rh == null)
            return PhotoFeedback.Metrics(null, null, brightness, null, false, false, epochDay)
        val shoulderPx = hypot((ls.x - rs.x).toDouble(), (ls.y - rs.y).toDouble())
        val tilt = Math.toDegrees(atan2(abs(ls.y - rs.y).toDouble(), abs(ls.x - rs.x).toDouble().coerceAtLeast(1.0)))
        val shoulderY = (ls.y + rs.y) / 2; val hipY = (lh.y + rh.y) / 2
        val torso = (hipY - shoulderY).toDouble()
        val cx = ((lh.x + rh.x) / 2).toInt()
        val fullBody = la != null && ra != null && nose != null
        // Arms out: both wrists well clear of the body's centre line (otherwise they'd merge with the waist outline).
        val armsOut = side || (lw != null && rw != null && abs(lw.x - cx) > shoulderPx * 0.75 && abs(rw.x - cx) > shoulderPx * 0.75)

        val segmenter = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        val mask = runCatching { Tasks.await(segmenter.process(image)) }.getOrNull()
        segmenter.close()
        var ratio: Double? = null
        if (mask != null && armsOut && torso > 20) {
            val mw = mask.width; val mh = mask.height
            val buf = mask.buffer.order(ByteOrder.nativeOrder()).asFloatBuffer()
            val arr = FloatArray(mw * mh); buf.get(arr)
            val sx = mw.toFloat() / w; val sy = mh.toFloat() / h
            val from = ((shoulderY + torso * 0.5) * sy).toInt(); val to = ((hipY - torso * 0.05) * sy).toInt()
            val narrow = PhotoFeedback.narrowest(arr, mw, mh, from, to, (cx * sx).toInt())
            if (narrow != null) ratio = if (side) (narrow / sx) / torso else (narrow / sx) / shoulderPx
        }
        return PhotoFeedback.Metrics(ratio, shoulderPx / w, brightness, tilt, fullBody, armsOut, epochDay)
    }
}
