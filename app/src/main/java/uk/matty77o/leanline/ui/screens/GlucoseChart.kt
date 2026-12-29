package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.glucose.CamApsListener
import uk.matty77o.leanline.glucose.CamApsStatus
import uk.matty77o.leanline.glucose.GlucoseLemy
import uk.matty77o.leanline.setup.AppSetup
import uk.matty77o.leanline.ui.ButtonText
import java.time.Instant

/** A reading on the chart, and a meal marker (carbs logged at a time). */
data class GPoint(val ms: Long, val mmol: Double)
data class GMeal(val ms: Long, val carbs: Double)

private val InRange = Color(0xFF4CD964); private val High = Color(0xFFFFCC00); private val VeryHigh = Color(0xFFFF9500); private val Low = Color(0xFFFF3B30)
fun glucoseColour(v: Double) = when { v < 3.9 -> Low; v > 13.9 -> VeryHigh; v > 10.0 -> High; else -> InRange }

/** A Nightscout-style chart: dark panel, target band, coloured dots, meal markers, hour labels. */
@Composable
fun NightscoutChart(points: List<GPoint>, meals: List<GMeal>, hours: Int, nowMs: Long, modifier: Modifier = Modifier) {
    val from = nowMs - hours * 3_600_000L
    val pts = points.filter { it.ms >= from }
    val top = maxOf(15.0, (pts.maxOfOrNull { it.mmol } ?: 0.0) + 1.0).coerceAtMost(25.0)
    Canvas(modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0E0E10))) {
        val left = 8f; val right = size.width - 46f; val topY = 12f; val bottom = size.height - 30f
        fun x(ms: Long) = left + (right - left) * ((ms - from).toFloat() / (nowMs - from).toFloat())
        fun y(v: Double) = bottom - (bottom - topY) * ((v - 2.0) / (top - 2.0)).toFloat().coerceIn(0f, 1f)
        // target band and lines
        drawRect(Color(0x1A4CD964), Offset(left, y(10.0)), Size(right - left, y(3.9) - y(10.0)))
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        drawLine(High.copy(alpha = 0.6f), Offset(left, y(10.0)), Offset(right, y(10.0)), 2f, pathEffect = dash)
        drawLine(Low.copy(alpha = 0.6f), Offset(left, y(3.9)), Offset(right, y(3.9)), 2f, pathEffect = dash)
        val label = android.graphics.Paint().apply { color = Color(0xFF9A9A9A).toArgb(); textSize = 26f; isAntiAlias = true }
        drawIntoCanvas { c ->
            listOf(3.9, 10.0, 15.0, 20.0).filter { it < top }.forEach { v -> c.nativeCanvas.drawText(if (v % 1.0 == 0.0) v.toInt().toString() else v.toString(), right + 8f, y(v) + 9f, label) }
            // hour labels
            val step = when (hours) { 3 -> 1; 6 -> 1; 12 -> 3; else -> 6 } * 3_600_000L
            var t = (from / step + 1) * step
            while (t < nowMs) {
                val h = Instant.ofEpochMilli(t).atZone(uk.matty77o.leanline.data.Dates.zone).hour
                drawLine(Color(0x22FFFFFF), Offset(x(t), topY), Offset(x(t), bottom), 1f)
                c.nativeCanvas.drawText("%02d:00".format(h), x(t) - 30f, size.height - 6f, label)
                t += step
            }
        }
        // meal markers
        val mealPaint = android.graphics.Paint().apply { color = Color(0xFFFFB74D).toArgb(); textSize = 24f; isAntiAlias = true; isFakeBoldText = true }
        meals.filter { it.ms >= from && it.carbs >= 1 }.forEach { m ->
            val mx = x(m.ms)
            drawLine(Color(0x66FFB74D), Offset(mx, topY), Offset(mx, bottom), 2f, pathEffect = dash)
            drawCircle(Color(0xFFFFB74D), 7f, Offset(mx, bottom - 8f))
            drawIntoCanvas { it.nativeCanvas.drawText("${m.carbs.toInt()}g", mx + 6f, topY + 22f, mealPaint) }
        }
        // readings
        val r = if (hours <= 6) 6f else if (hours <= 12) 4.5f else 3.5f
        pts.forEach { p -> drawCircle(glucoseColour(p.mmol), r, Offset(x(p.ms), y(p.mmol))) }
        pts.maxByOrNull { it.ms }?.let { p -> drawCircle(Color.White, r + 3f, Offset(x(p.ms), y(p.mmol)), style = androidx.compose.ui.graphics.drawscope.Stroke(2f)) }
    }
}

/** Whether readings are coming in from CamAPS FX or Nightscout, and how to fix it if not. */
@Composable
fun GlucoseSourceBanner(lastReadingMs: Long?, onSync: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tick++ } }
    val camaps = AppSetup.source(ctx) == AppSetup.GlucoseSource.CAMAPS
    val good = Color(0xFF1D9E75); val warn = Color(0xFFEF9F27); val bad = Color(0xFFE24B4A)
    @Composable fun Banner(colour: Color, title: String, body: String?, actions: @Composable RowScope.() -> Unit = {}) {
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(colour.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(colour)); Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            body?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            Row(content = actions)
        }
    }
    val openCamAps = {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pkg = runCatching { pm.queryIntentActivities(launcher, 0).map { it.activityInfo.packageName }.firstOrNull { CamApsListener.isCamAps(it) } }.getOrNull()
        pkg?.let { pm.getLaunchIntentForPackage(it) }?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        Unit
    }
    if (camaps) {
        val st = remember(tick, lastReadingMs) { CamApsStatus.status(ctx, lastReadingMs) }
        when (st.state) {
            CamApsStatus.State.OK -> {}   // all good: the card's top line says so
            CamApsStatus.State.NO_ACCESS -> Banner(bad, "Lemy can't see CamAPS FX", "Allow Lemy to read notifications, so it can read CamAPS FX's glucose. Only CamAPS FX's notification is read, and nothing leaves your phone.") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(CamApsListener.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { ButtonText("Allow") } }
            CamApsStatus.State.NOT_RUNNING -> Banner(warn, "The notification reader isn't running",
                "Android has stopped Lemy's notification reader. Tap Restart. If that doesn't work, switch Lemy off and back on in Notification access, and on Samsung add Lemy to Never sleeping apps (Settings → Battery → Background usage limits).") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Restart") }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(CamApsListener.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { ButtonText("Notification access") } }
            CamApsStatus.State.NO_NOTIFICATION -> Banner(warn, "No CamAPS FX notification",
                "CamAPS FX's notification isn't showing, so there's nothing to read. Open CamAPS FX to bring it back, and don't swipe it away. If CamAPS FX's notifications are turned off in Android settings, turn them on (they can be silent).") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = openCamAps) { ButtonText("Open CamAPS FX") }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Check again") } }
            CamApsStatus.State.UNREADABLE -> Banner(warn, "Can't find a number in CamAPS FX's notification",
                "The notification is there, but it doesn't show a glucose value Lemy can read. Check CamAPS FX shows your glucose in its notification." + (st.raw?.let { "\nLeanline sees: \"$it\"" } ?: "")) {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = openCamAps) { ButtonText("Open CamAPS FX") }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Check again") } }
            CamApsStatus.State.NO_VALUE -> Banner(warn, "No reading in CamAPS FX right now",
                "CamAPS FX is showing \"---\" instead of a number. That happens while the sensor warms up or loses signal. Lemy picks the reading up as soon as a number shows." +
                    (st.minutesSinceReading?.let { "\nLast reading Lemy got: $it min ago." } ?: "")) {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = openCamAps) { ButtonText("Open CamAPS FX") }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Check again") } }
            CamApsStatus.State.STALE -> Banner(warn, "No new reading for ${st.minutesSinceReading} min",
                "CamAPS FX may have lost the sensor signal, or its notification was dismissed or paused. Open CamAPS FX to check. On Samsung, make sure Lemy is in Never sleeping apps.") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = openCamAps) { ButtonText("Open CamAPS FX") }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Check again") } }
            CamApsStatus.State.WAITING -> Banner(warn, "Waiting for CamAPS FX", "Lemy can read notifications. The first reading arrives when CamAPS FX next updates (about every 5 minutes).") {
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { CamApsListener.recheck(ctx); tick++ }) { ButtonText("Check now") } }
        }
    } else if (uk.matty77o.leanline.net.Nightscout.config(ctx) != null) {
        val err = remember(tick) { GlucoseLemy.nsError(ctx) }
        val mins = lastReadingMs?.let { (System.currentTimeMillis() - it) / 60_000L }
        when {
            err != null -> Banner(bad, "Nightscout problem", err) { uk.matty77o.leanline.ui.SoftPillButton(onClick = onSync) { ButtonText("Try again") } }
            mins == null || mins > 15 -> Banner(warn, if (mins == null) "No Nightscout readings yet" else "No new Nightscout reading for $mins min",
                "Your uploader (phone app or CGM) may have stopped sending to Nightscout.") { uk.matty77o.leanline.ui.SoftPillButton(onClick = onSync) { ButtonText("Sync now") } }
            else -> {}   // all good: the card's top line says so
        }
    }
}

/** Small 3h / 6h / 12h / 24h tabs, tucked above the chart. */
@Composable
fun ChartRangePills(hours: Int, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        listOf(3, 6, 12, 24).forEach { h ->
            val on = h == hours
            Text("${h}h", style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { set(h) }.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}

/** One slim line from Lemy, only when there's something worth saying. */
@Composable
fun LemyGlucoseLine(text: String, @Suppress("UNUSED_PARAMETER") title: String = "") {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x1FCD781E)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        uk.matty77o.leanline.ui.LemyIcon(26.dp); Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

