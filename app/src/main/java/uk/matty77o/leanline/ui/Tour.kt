package uk.matty77o.leanline.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Lemy's tour: Lemy walks you round each tab and says what everything does. Shown once after setup, and once after
 * updating to a version with a newer tour. Can be taken again from Me.
 */
object Tour {
    /** Bump when the tour changes enough to show it again after an update. */
    const val VERSION = 1
    private fun p(ctx: android.content.Context) = ctx.getSharedPreferences("lemy_tour", android.content.Context.MODE_PRIVATE)
    fun due(ctx: android.content.Context) = p(ctx).getInt("done", 0) < VERSION && android.os.Build.FINGERPRINT != "robolectric"
    fun done(ctx: android.content.Context) = p(ctx).edit().putInt("done", VERSION).apply()

    /** Only people with epilepsy hear about the seizure button. */
    @Volatile var showSeizure = false

    /** Set from Me → Take the tour. */
    var requested by androidx.compose.runtime.mutableStateOf(false)

    /** Where things are on screen, so Lemy can shine a light on them. */
    val targets = mutableStateMapOf<String, Rect>()

    data class Step(val tab: Tab, val target: String?, val title: String, val lines: List<String>, val mood: uk.matty77o.leanline.lemy.Mood)

    val STEPS = listOf(
        Step(Tab.TODAY, null, "Hi, I'm ${uk.matty77o.leanline.lemy.LemyName.value}!", listOf(
            "I'll show you round. It takes about a minute.",
            "Tap Next to follow me, or Skip if you'd rather explore."), uk.matty77o.leanline.lemy.Mood.HAPPY),
        Step(Tab.TODAY, "tab_TODAY", "Today", listOf(
            "🎯 The big ring: calories left today, plus your protein, carbs and fat.",
            "🍽️ What each meal still has room for.",
            "📈 Your glucose, if it's linked, with meals and exercise on the chart.",
            "🏆 Rewards, forfeits and your break, plus feast days when they're near.",
            "🚨 The \"I had a seizure\" button pauses exercise and calories safely."), uk.matty77o.leanline.lemy.Mood.PROUD),
        Step(Tab.TODAY, "plus", "The + button", listOf(
            "Add from anywhere: food for any meal, a barcode scan, a weigh-in, a glass of water or a trip to the loo.",
            "It's the quickest way to log."), uk.matty77o.leanline.lemy.Mood.CHEEKY),
        Step(Tab.DIARY, "tab_DIARY", "Diary", listOf(
            "📒 Everything you've eaten, meal by meal, for any day.",
            "🗓️ Week's meals: a plan for every meal with a shopping list and PDF.",
            "🛒 Shopping, 🍴 Eating out, and More: recipes, what's in your cupboards, plan tomorrow and the meal & exercise scheduler."), uk.matty77o.leanline.lemy.Mood.HAPPY),
        Step(Tab.MOVE, "tab_MOVE", "Move", listOf(
            "🏃 Log a workout, go on a GPS walk, dance, or earn extra calories.",
            "⏰ The hourly move alarm and 🔒 my exercise lock keep you going.",
            "✨ Moves fit your day: what you've eaten, drunk and the loo all count."), uk.matty77o.leanline.lemy.Mood.SURPRISED),
        Step(Tab.PROGRESS, "tab_PROGRESS", "Progress", listOf(
            "⚖️ Your weight trend. Press and drag the chart to read any day.",
            "💡 Insights: what's working, achievements, waist and photos.",
            "📄 Reports you can share with your GP or diabetes team."), uk.matty77o.leanline.lemy.Mood.PROUD),
        Step(Tab.ME, "tab_ME", "Me", listOf(
            "🔔 Me and my reminders, 🎉 the feast days you celebrate, your setup and goals.",
            "💾 Backups, the look of the app, and What's new."), uk.matty77o.leanline.lemy.Mood.HAPPY),
        Step(Tab.TODAY, null, "Rewards and forfeits", listOf(
            "🏆 Rewards are hard to get: a day off, treat days, lock skips and more.",
            "😈 Slip up and you'll get a forfeit the next day. Do the task in time and nothing happens.",
            "🛋️ You've got one free break to start with. Use it wisely!"), uk.matty77o.leanline.lemy.Mood.CHEEKY),
        Step(Tab.TODAY, null, "That's the tour!", listOf(
            "You can take it again any time from Me → Take the tour.",
            "Now go and log something. I'll be watching. 👀"), uk.matty77o.leanline.lemy.Mood.HAPPY),
    )
}

/** Marks something the tour can point at. */
fun Modifier.tourTarget(key: String): Modifier = onGloballyPositioned { Tour.targets[key] = it.boundsInRoot() }

/**
 * The tour on top of the app: everything dims except the spotlight, and Lemy explains in a panel at the top.
 * [step] is drawn as-is so it can be screenshotted; the caller moves between steps and tabs.
 */
@Composable
fun TourOverlay(step: Int, onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    val s = Tour.STEPS[step.coerceIn(0, Tour.STEPS.lastIndex)]
    val rect = s.target?.let { Tour.targets[it] }
    val reduced = LocalReducedMotion.current
    val pulse = if (reduced) 0.5f else androidx.compose.animation.core.rememberInfiniteTransition(label = "tour")
        .animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300),
            androidx.compose.animation.core.RepeatMode.Reverse), label = "p").value
    val cx by animateFloatAsState(rect?.center?.x ?: -1f, spring(dampingRatio = 0.75f, stiffness = 300f), label = "cx")
    val cy by animateFloatAsState(rect?.center?.y ?: -1f, spring(dampingRatio = 0.75f, stiffness = 300f), label = "cy")
    val rw by animateFloatAsState(rect?.width ?: 0f, spring(dampingRatio = 0.75f, stiffness = 300f), label = "rw")
    val rh by animateFloatAsState(rect?.height ?: 0f, spring(dampingRatio = 0.75f, stiffness = 300f), label = "rh")
    val accent = Color(0xFFFFC56B)

    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { onNext() }) {
        // The dim layer with a soft spotlight hole.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color(0xE60A0818))
            if (rect != null && cx >= 0f) {
                val pad = 10.dp.toPx() + 4.dp.toPx() * pulse
                val tl = Offset(cx - rw / 2 - pad, cy - rh / 2 - pad); val sz = Size(rw + pad * 2, rh + pad * 2)
                drawRoundRect(Color.Black, tl, sz, CornerRadius(sz.height / 2), blendMode = BlendMode.Clear)
                drawRoundRect(accent.copy(alpha = 0.55f + 0.35f * pulse), tl, sz, CornerRadius(sz.height / 2), style = Stroke(3.dp.toPx()))
                drawRoundRect(accent.copy(alpha = 0.18f * (1f - pulse)), Offset(tl.x - 10f * pulse, tl.y - 10f * pulse),
                    Size(sz.width + 20f * pulse, sz.height + 20f * pulse), CornerRadius(sz.height / 2 + 10f * pulse), style = Stroke(6.dp.toPx()))
            }
        }
        AnimatedContent(step, transitionSpec = {
            if (reduced) fadeIn() togetherWith fadeOut()
            else (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 380f)) { if (targetState > initialState) it / 4 else -it / 4 } + fadeIn()) togetherWith fadeOut()
        }, label = "tourStep", modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp)) { i ->
            val st = Tour.STEPS[i.coerceIn(0, Tour.STEPS.lastIndex)]
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(0xFF1C1236))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(32.dp)).padding(20.dp)
                .clickable(remember { MutableInteractionSource() }, null) { }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(76.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                        AndroidView(factory = { c -> uk.matty77o.leanline.lemy.LemyView(c).apply { cave = false; showInstantly(); mood = st.mood; pettable = true } },
                            update = { it.mood = st.mood }, modifier = Modifier.size(64.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text("LEMY'S TOUR · ${i + 1} of ${Tour.STEPS.size}", color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(st.title, color = Color(0xFFF6F4FF), style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Spacer(Modifier.height(12.dp))
                st.lines.filter { Tour.showSeizure || !it.contains("seizure") }.forEach { Text(it, color = Color(0xFFCFCBE0), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 3.dp)) }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    Tour.STEPS.indices.forEach { d ->
                        Box(Modifier.height(6.dp).width(if (d == i) 22.dp else 6.dp).clip(CircleShape)
                            .background(if (d == i) accent else Color.White.copy(alpha = if (d < i) 0.5f else 0.2f)))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i < Tour.STEPS.lastIndex) uk.matty77o.leanline.ui.SoftPillButton(onClick = onSkip) { Text("Skip", color = Color(0xFF9C98B2)) }
                    Spacer(Modifier.weight(1f))
                    if (i > 0) uk.matty77o.leanline.ui.SoftPillButton(onClick = onBack) { Text("Back", color = Color(0xFFF6F4FF)) }
                    uk.matty77o.leanline.ui.PillButton(onClick = onNext, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF1C1236))) {
                        Text(if (i == Tour.STEPS.lastIndex) "Let's go" else if (i == 0) "Show me" else "Next") }
                }
            }
        }
    }
}
