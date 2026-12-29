package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.ui.LocalDark
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Web Mercator helpers in "world pixels" for a given zoom and tile size. Pure maths, testable. */
object Mercator {
    fun x(lon: Double, z: Int, tile: Double) = (lon + 180.0) / 360.0 * (1 shl z) * tile
    fun y(lat: Double, z: Int, tile: Double): Double {
        val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (1 shl z) * tile
    }
    /** Highest zoom (≤ 17) where the route plus padding fits the box. */
    fun zoom(pts: List<Pair<Double, Double>>, wPx: Double, hPx: Double, tile: Double, pad: Double): Int {
        for (z in 17 downTo 2) {
            val xs = pts.map { x(it.second, z, tile) }; val ys = pts.map { y(it.first, z, tile) }
            if (xs.max() - xs.min() <= wPx - 2 * pad && ys.max() - ys.min() <= hPx - 2 * pad) return z
        }
        return 2
    }
}

private object MapPrefs {
    fun on(ctx: Context) = ctx.getSharedPreferences("route_map", Context.MODE_PRIVATE).getBoolean("osm", true)
    fun set(ctx: Context, v: Boolean) = ctx.getSharedPreferences("route_map", Context.MODE_PRIVATE).edit().putBoolean("osm", v).apply()
}

/** OpenStreetMap tiles, cached on the phone for 30 days (OSM asks apps to cache and to send a real User-Agent). */
private object Tiles {
    private const val AGE_MS = 30L * 24 * 3600 * 1000
    suspend fun get(ctx: Context, z: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = File(File(ctx.cacheDir, "map_tiles").apply { mkdirs() }, "${z}_${x}_$y.png")
        runCatching {
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > AGE_MS) {
                val c = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "Lemy/2.6 (Android; https://github.com/Matty77o/Lemy)")
                c.connectTimeout = 10000; c.readTimeout = 15000
                if (c.responseCode == 200) c.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }
                c.disconnect()
            }
            BitmapFactory.decodeFile(f.path)?.asImageBitmap()
        }.getOrNull() ?: runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
    }
}

fun decodeRoute(encoded: String): List<Pair<Double, Double>> =
    encoded.split(';').mapNotNull { p -> p.split(',').takeIf { it.size == 2 }?.let { (a, b) -> a.toDoubleOrNull()?.let { la -> b.toDoubleOrNull()?.let { lo -> la to lo } } } }

/**
 * The route on a map. Map pictures come from OpenStreetMap (on by default, as asked), which means asking their
 * server for the area you walked in. "Hide maps" turns it off: the plain drawn route, nothing leaves the phone.
 */
@Composable
fun RouteMap(encoded: String) {
    val pts = remember(encoded) { decodeRoute(encoded) }
    if (pts.size < 2) return
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(MapPrefs.on(ctx)) }
    val dark = LocalDark.current
    val line = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current.density
    val tile = 256.0 * maxOf(1.0, density / 2.0)
    val tiles = remember(encoded) { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp).height(230.dp).clip(RoundedCornerShape(20.dp))
        .background(if (on) Color(if (dark) 0xFF20262B else 0xFFE8EEF0) else MaterialTheme.colorScheme.surfaceVariant)) {
        val wPx = constraints.maxWidth.toDouble(); val hPx = constraints.maxHeight.toDouble()
        val pad = 28.0 * density
        val z = remember(encoded, wPx, hPx) { Mercator.zoom(pts, wPx, hPx, tile, pad) }
        val xs = pts.map { Mercator.x(it.second, z, tile) }; val ys = pts.map { Mercator.y(it.first, z, tile) }
        val left = (xs.min() + xs.max()) / 2 - wPx / 2; val top = (ys.min() + ys.max()) / 2 - hPx / 2
        val tx0 = floor(left / tile).toInt(); val tx1 = floor((left + wPx) / tile).toInt()
        val ty0 = floor(top / tile).toInt(); val ty1 = floor((top + hPx) / tile).toInt()
        val n = 1 shl z

        if (on) LaunchedEffect(z, tx0, ty0, tx1, ty1) {
            for (tx in tx0..tx1) for (ty in ty0..ty1) {
                if (ty !in 0 until n) continue
                val key = Triple(z, ((tx % n) + n) % n, ty)
                if (key !in tiles) Tiles.get(ctx, z, key.second, ty)?.let { tiles[key] = it }
            }
        }
        val dim = remember(dark) { if (dark) ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            0.62f, 0f, 0f, 0f, -8f, 0f, 0.62f, 0f, 0f, -8f, 0f, 0f, 0.66f, 0f, -4f, 0f, 0f, 0f, 1f, 0f))) else null }

        Canvas(Modifier.fillMaxSize()) {
            val fit: List<Offset>
            if (on) {
                val t = tile.toFloat()
                for (tx in tx0..tx1) for (ty in ty0..ty1) {
                    val img = tiles[Triple(z, ((tx % n) + n) % n, ty)] ?: continue
                    val dx = (tx * tile - left).toFloat(); val dy = (ty * tile - top).toFloat()
                    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(dx.toInt(), dy.toInt()),
                        IntSize(kotlin.math.ceil(t).toInt() + 1, kotlin.math.ceil(t).toInt() + 1), colorFilter = dim)
                }
                fit = pts.indices.map { Offset((xs[it] - left).toFloat(), (ys[it] - top).toFloat()) }
            } else {
                // Plain sketch: same projection, centred, no tiles.
                fit = pts.indices.map { Offset((xs[it] - left).toFloat(), (ys[it] - top).toFloat()) }
            }
            val path = Path().apply { fit.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            val w = 5.dp.toPx()
            drawPath(path, Color.White.copy(alpha = if (on) 0.9f else 0.35f), style = Stroke(w + 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, line, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            fun pin(o: Offset, c: Color) { drawCircle(Color.White, 8.dp.toPx(), o); drawCircle(c, 5.5.dp.toPx(), o) }
            pin(fit.first(), Color(0xFF2EB872)); pin(fit.last(), Color(0xFFE5484D))
        }
        if (on) Text("© OpenStreetMap contributors", fontSize = 10.sp, color = Color(0xFF333333),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("● Start  ", color = Color(0xFF2EB872), fontSize = 12.sp)
        Text("● Finish", color = Color(0xFFE5484D), fontSize = 12.sp, modifier = Modifier.weight(1f))
        uk.matty77o.leanline.ui.SoftPillButton(onClick = { on = !on; MapPrefs.set(ctx, on) }) { Text(if (on) "Hide maps" else "Show map") }
    }
    Note(if (on) "Map pictures are loaded from OpenStreetMap for the area of your walk and kept on the phone for 30 days."
        else "Maps are off: the route is drawn on the phone and nothing is sent.")
}
