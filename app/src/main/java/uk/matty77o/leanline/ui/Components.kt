package uk.matty77o.leanline.ui

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role

import androidx.compose.runtime.collectAsState

import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.composed
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
fun f1(v: Double) = String.format(Locale.UK, "%.2f", v)
fun f2(v: Double) = String.format(Locale.UK, "%.2f", v)
/** One decimal place, the way glucose meters, CGMs and scales show readings (4.9 mmol/L, not 4.94). */
fun d1(v: Double) = String.format(Locale.UK, "%.1f", v)
fun String.toDoubleUk(): Double? = trim().replace(',', '.').toDoubleOrNull()
/** A change where positive means lost: "0.06 kg lost" in green, or "0.06 kg gained" in orange. Never a minus "lost". */
fun lostWord(v: Double) = if (v < -0.005) "gained" else "lost"
fun lostColor(v: Double) = if (v < -0.005) OneUi.Orange else OneUi.Green

fun signedKg(v: Double) = (if (v > 0) "+" else if (v < 0) "−" else "") + f1(abs(v)) + " kg"

@Composable
fun animSpec(ms: Int = 900) = if (LocalReducedMotion.current) snap<Float>() else tween(ms)

val CardShape = RoundedCornerShape(32.dp)
val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

// ------------------------------------------------------------------ page structure

/** Top-level tab page: One UI large title that sits low, then content. */
@Composable
fun TabPage(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null, compact: Boolean = false, showPlus: Boolean = false, content: LazyListScope.() -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    // Extra space at the bottom so the floating nav bar never covers the last card.
    // On wide screens the page keeps a comfortable reading width instead of stretching.
    LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 26.dp, end = 14.dp, top = if (compact) 12.dp else 64.dp, bottom = if (compact) 8.dp else 22.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
                        if (showPlus) PlusBadge(if (compact) 30.dp else 40.dp, Modifier.padding(start = if (compact) 8.dp else 12.dp))
                    }
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Muted, modifier = Modifier.padding(top = if (compact) 0.dp else 4.dp))
                }
                action?.invoke()
            }
        }
        content()
    }
    CollapsedBar(title, state, null, showPlus)
    }
}

/** When the big title scrolls away, a slim bar with the title fades in at the top (Android 17 style). */
@Composable
private fun CollapsedBar(title: String, state: androidx.compose.foundation.lazy.LazyListState, onBack: (() -> Unit)?, showPlus: Boolean = false) {
    val show by remember { androidx.compose.runtime.derivedStateOf { state.firstVisibleItemIndex > 0 } }
    androidx.compose.animation.AnimatedVisibility(show, enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it / 3 },
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { -it / 3 }) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f)).statusBarsPadding()
            .padding(start = if (onBack != null) 12.dp else 26.dp, end = 16.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) { HeaderButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(40.dp), onBack); Spacer(Modifier.width(12.dp)) }
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (showPlus) PlusBadge(24.dp, Modifier.padding(start = 8.dp))
        }
    }
}

/** With Lemy Plus: a small "PLUS" pill after the title ("Today PLUS"). Nothing without Plus. */
@Composable
fun PlusBadge(size: Dp, modifier: Modifier = Modifier) {
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    if (!plus) return
    val amber = Color(0xFFF2B24F)
    // Sized from the title: smaller on the slim scrolled bar.
    val small = size < 28.dp
    Box(modifier.semantics { contentDescription = "Lemy Plus" }
        .clip(RoundedCornerShape(50))
        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(amber.copy(alpha = 0.22f), amber.copy(alpha = 0.12f))))
        .border(1.dp, amber.copy(alpha = 0.55f), RoundedCornerShape(50))
        .padding(horizontal = if (small) 7.dp else 10.dp, vertical = if (small) 2.dp else 3.dp)) {
        Text("PLUS", color = amber, fontWeight = FontWeight.Bold, fontSize = if (small) 10.sp else 12.sp,
            letterSpacing = 1.2.sp, lineHeight = if (small) 12.sp else 14.sp)
    }
}

/** Sub-page with a back arrow. */
@Composable
fun SubPage(title: String, onBack: () -> Unit, subtitle: String? = null, look: ToolLook? = null, content: LazyListScope.() -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    if (look != null) ToolHeaderGlow(look, Modifier.align(Alignment.TopCenter).graphicsLayer {
        // The glow scrolls away with the header.
        translationY = if (state.firstVisibleItemIndex > 0) -10_000f else -state.firstVisibleItemScrollOffset.toFloat()
    })
    LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
                HeaderButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.padding(start = 16.dp, top = 4.dp), onBack)
                if (look != null) Box(Modifier.padding(start = 26.dp, top = 22.dp)) { ToolEmoji(look, 64.dp, RoundedCornerShape(22.dp)) }
                Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(start = 26.dp, end = 24.dp, top = if (look != null) 14.dp else 24.dp))
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Muted, modifier = Modifier.padding(start = 26.dp, end = 24.dp, top = 6.dp))
                Spacer(Modifier.height(18.dp))
            }
        }
        content()
    }
    CollapsedBar(title, state, onBack)
    }
}

@Composable
fun SectionLabel(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 20.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAction).padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) {
    // 3.0: tonal cards on a tinted background, no outlines; they settle in with a soft spring.
    val reduced = LocalReducedMotion.current
    val appear = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 300f)) }
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .graphicsLayer { alpha = 0.4f + 0.6f * appear.value; translationY = (1f - appear.value) * 18.dp.toPx() }.clip(CardShape)
            .then(if (onClick != null) Modifier.bouncyClick(onClick) else Modifier),
        color = MaterialTheme.colorScheme.surface, shape = CardShape
    ) { Column(Modifier.padding(padding), content = content) }
}

/** One UI 9.5's fine, slightly shiny edge on cards, tiles and floating bars. */
@Composable
fun glassEdge(): Color = if (LocalDark.current) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)

/** One UI 9.5 round header button: raised, with a fine edge and a soft shadow. */
@Composable
fun HeaderButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
        .bouncyClick(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
    }
}

/** Backwards-compatible name. */
@Composable
fun OCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = AppCard(modifier, onClick, content = content)

@Composable
fun CardTitle(text: String, trailing: String? = null, icon: ImageVector? = null, tint: Color = OneUi.Blue) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconBadge(icon, tint, 36.dp); Spacer(Modifier.width(12.dp)) }
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = Muted)
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun EmojiBadge(emoji: String, tint: Color, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size.value * 0.45f).sp)
    }
}

// ------------------------------------------------------------------ grouped lists (One UI settings style)

@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) = AppCard(padding = 0.dp) { Column(Modifier.padding(vertical = 6.dp), content = content) }

@Composable
fun ListRow(title: String, subtitle: String? = null, icon: ImageVector? = null, tint: Color = OneUi.Blue, value: String? = null,
            chevron: Boolean = true, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconBadge(icon, tint, 38.dp); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 2.dp))
        }
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 8.dp))
        trailing?.invoke()
        if (chevron && onClick != null && trailing == null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Muted)
    }
}

@Composable
fun RowDivider(inset: Dp = 74.dp) = HorizontalDivider(Modifier.padding(start = inset, end = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

// ------------------------------------------------------------------ data display

@Composable
fun Expandable(title: String, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { open = !open }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { Column(content = content) }
    }
}

@Composable
fun Ring(progress: Double, size: Dp, stroke: Dp, color: Color, modifier: Modifier = Modifier, track: Color = MaterialTheme.colorScheme.surfaceVariant,
         brush: Brush? = null, center: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.toFloat().coerceIn(0f, 1f), animSpec(1100), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx(); val d = this.size.minDimension - sw; val tl = Offset(sw / 2, sw / 2)
            drawArc(track, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            if (p > 0f) {
                if (brush != null) drawArc(brush, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
                else drawArc(color, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        center()
    }
}

@Composable
fun AnimatedNumber(value: Double, format: (Double) -> String, style: TextStyle, color: Color = Color.Unspecified) {
    val v by animateFloatAsState(value.toFloat(), animSpec(900), label = "num")
    FitLine(format(v.toDouble()), style = style, color = color)
}

/**
 * One line that never wraps: if it doesn't fit (narrow phone, large text setting), the text shrinks until it does,
 * down to [minScale] of its size, then ends with "…". Used for numbers and short labels.
 */
@Composable
fun FitLine(text: String, modifier: Modifier = Modifier, style: TextStyle = androidx.compose.material3.LocalTextStyle.current,
            color: Color = Color.Unspecified, textAlign: androidx.compose.ui.text.style.TextAlign? = null, minScale: Float = 0.6f) {
    // Measured before drawing (no flicker, no extra frames): shrink until it fits the width it's given.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = if (style.fontSize.isSpecified) style.fontSize else androidx.compose.material3.MaterialTheme.typography.bodyLarge.fontSize
    val align = when (textAlign) { androidx.compose.ui.text.style.TextAlign.Center -> Alignment.Center
        androidx.compose.ui.text.style.TextAlign.End, androidx.compose.ui.text.style.TextAlign.Right -> Alignment.CenterEnd; else -> Alignment.CenterStart }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = align) {
        val maxW = constraints.maxWidth
        val fitted = remember(text, style, maxW) {
            var sc = 1f
            fun st(k: Float) = style.copy(fontSize = base * k, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
            if (maxW != androidx.compose.ui.unit.Constraints.Infinity)
                while (sc > minScale && measurer.measure(text, st(sc), softWrap = false, maxLines = 1).size.width > maxW) sc -= 0.03f
            st(sc.coerceAtLeast(minScale))
        }
        Text(text, style = fitted, color = color, textAlign = textAlign, maxLines = 1, softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}


@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified, small: String? = null) {
    Column(modifier) {
        FitLine(value, style = MaterialTheme.typography.titleLarge, color = valueColor)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 2)
        if (small != null) Text(small, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

@Composable
fun KeyValue(label: String, value: String, note: String? = null, valueColor: Color = Color.Unspecified) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        // Side by side when both fit on one line; otherwise the value goes underneath the label at full width,
        // so a long value never squeezes the label into one letter per line.
        androidx.compose.ui.layout.Layout(content = {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = valueColor)
        }) { ms, c ->
            val gap = 12.dp.roundToPx()
            val w = if (c.hasBoundedWidth) c.maxWidth else (ms[0].maxIntrinsicWidth(0) + gap + ms[1].maxIntrinsicWidth(0))
            val lw = ms[0].maxIntrinsicWidth(0); val vw = ms[1].maxIntrinsicWidth(0)
            val free = c.copy(minWidth = 0, minHeight = 0)
            if (lw + gap + vw <= w) {
                val l = ms[0].measure(free.copy(maxWidth = w - vw - gap)); val v = ms[1].measure(free.copy(maxWidth = vw))
                val h = maxOf(l.height, v.height)
                layout(w, h) { l.place(0, (h - l.height) / 2); v.place(w - v.width, (h - v.height) / 2) }
            } else {
                val l = ms[0].measure(free.copy(maxWidth = w)); val v = ms[1].measure(free.copy(maxWidth = w))
                val top = 2.dp.roundToPx()
                layout(w, l.height + top + v.height) { l.place(0, 0); v.place(0, l.height + top) }
            }
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun Bar(fraction: Double, color: Color, track: Color = MaterialTheme.colorScheme.surfaceVariant, height: Dp = 8.dp) {
    val p by animateFloatAsState(fraction.toFloat().coerceIn(0f, 1f), animSpec(), label = "bar")
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxWidth(p).height(height).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun MacroBar(label: String, consumed: Double, target: Double, unit: String, color: Color, limit: Boolean = false, dp: Int = 0) {
    val over = consumed > target && target > 0
    val fmt: (Double) -> String = { if (dp == 1) f1(it) else f0(it) }
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${fmt(consumed)} / ${fmt(target)} $unit", style = MaterialTheme.typography.labelLarge,
                color = if (over && limit) OneUi.Red else MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(8.dp))
        Bar(if (target > 0) consumed / target else 0.0, if (over && limit) OneUi.Red else color)
    }
}

/** Compact macro column used in the hero card. */
@Composable
fun MacroMini(label: String, consumed: Double, target: Double, color: Color, onColor: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = onColor.copy(alpha = 0.85f))
        Spacer(Modifier.height(6.dp))
        Bar(if (target > 0) consumed / target else 0.0, color, track = onColor.copy(alpha = 0.25f), height = 6.dp)
        Spacer(Modifier.height(6.dp))
        Text("${f0(consumed)} / ${f0(target)} g", style = MaterialTheme.typography.labelMedium, color = onColor)
    }
}

/** A pill with a person's name (who made a recipe). Each name keeps its own colour, so Matt and Sev are easy to tell apart. */
@Composable
fun PersonTag(name: String) {
    val palette = listOf(OneUi.Blue, OneUi.Pink, OneUi.Teal, OneUi.Purple, OneUi.Orange)
    Tag(name, palette[Math.floorMod(name.trim().lowercase().hashCode(), palette.size)])
}

@Composable
fun Tag(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 4.dp))
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
    MoreText(text, modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Muted)

/** Words that mean a note is about safety or health, so it's always shown in full. */
private val ALWAYS_FULL = Regex("(?i)insulin|hypo|seizure|emergency|999|111|doctor|\\bGP\\b|medic|diabet|pregnan|eating disorder|safe minimum|safety|warning|allerg|epilep|glucose|blood")

/**
 * Explanations that collapse to a couple of lines with "More" to read the rest, so settings pages stay tidy.
 * Anything about safety or health is always shown in full.
 */
@Composable
fun MoreText(text: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
             color: Color = Muted, collapsedLines: Int = 2, textAlign: TextAlign? = null) {
    val full = text.length < 140 || ALWAYS_FULL.containsMatchIn(text)
    if (full) { Text(text, modifier, style = style, color = color, textAlign = textAlign); return }
    var open by remember(text) { mutableStateOf(false) }
    Column(modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 500f))) {
        Text(text, style = style, color = color, textAlign = textAlign, maxLines = if (open) Int.MAX_VALUE else collapsedLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        // Long enough to always run past two lines on a phone, so "More" is always offered.
        Text(if (open) "Less" else "More", style = style.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 4.dp, horizontal = 2.dp))
    }
}

@Composable
fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(modifier.clip(RoundedCornerShape(50)).background(bg).bouncyClick(onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) { FitText(text, MaterialTheme.typography.labelLarge, fg, minSize = 11.sp) }
}

/**
 * Text that never wraps mid-word: it stays on its own lines (only where the text has a line break) and shrinks
 * slightly if it's too wide for the space, down to [minSize].
 */
@Composable
fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier,
            minSize: androidx.compose.ui.unit.TextUnit = 10.sp, textAlign: TextAlign = TextAlign.Center) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val maxW = constraints.maxWidth
        val fitted = remember(text, style, maxW) {
            var s = style
            if (maxW != androidx.compose.ui.unit.Constraints.Infinity) {
                while (s.fontSize.value > minSize.value && measurer.measure(text, s, softWrap = false).size.width > maxW)
                    s = s.copy(fontSize = (s.fontSize.value - 0.5f).sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
            }
            s
        }
        Text(text, style = fitted, color = color, textAlign = textAlign, softWrap = false, maxLines = text.count { it == '\n' } + 1)
    }
}

/** A button label that stays on one line (shrinking a touch if it must). */
@Composable
fun ButtonText(text: String) = FitText(text, MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current)

@Composable
fun PillRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // A segmented switch: one soft track, with the chosen option as a filled pill that slides across.
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp)) {
        // Longer labels get a little more room, so "Tomorrow" doesn't shrink next to "Today".
        options.forEachIndexed { i, s ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, label = "seg")
            val fg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, label = "segText")
            Box(Modifier.weight(s.length.coerceIn(3, 14) + 5f).clip(RoundedCornerShape(50)).background(bg)
                .clickable { if (!on) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onSelect(i) }
                .semantics { this.selected = on; role = androidx.compose.ui.semantics.Role.Tab }
                .padding(horizontal = 6.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                FitText(s, MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium), fg, minSize = 11.sp)
            }
        }
    }
}

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, suffix: String? = null,
             error: Boolean = false, decimal: Boolean = true) {
    androidx.compose.material3.TextField(
        value = value, onValueChange = { s -> onChange(s.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) }, singleLine = true, isError = error,
        suffix = if (suffix != null) ({ Text(suffix) }) else null,
        textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        shape = RoundedCornerShape(18.dp), modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
        colors = filledFieldColors()
    )
}

/** Soft filled fields with no underline, matching the app's tonal cards. */
@Composable
fun filledFieldColors() = androidx.compose.material3.TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    errorContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent)

@Composable
fun TextFieldRow(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String? = null,
                 visual: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None) {
    androidx.compose.material3.TextField(value, onChange, modifier.fillMaxWidth().padding(vertical = 5.dp), label = { Text(label) }, singleLine = true,
        placeholder = placeholder?.let { { Text(it) } }, visualTransformation = visual, shape = RoundedCornerShape(18.dp),
        colors = filledFieldColors())
}

@Composable
fun SkeletonRows(n: Int = 5) {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.35f, 0.8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Column {
        repeat(n) {
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(7.dp)).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.4f).height(10.dp).clip(RoundedCornerShape(5.dp)).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
    }
}

/** Small tappable summary tile for the dashboard grid. */
@Composable
fun Tile(icon: ImageVector, tint: Color, label: String, value: String, sub: String?, modifier: Modifier = Modifier,
         extra: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Surface(modifier.clip(RoundedCornerShape(24.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, tint, 32.dp); Spacer(Modifier.width(10.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
            extra?.invoke()
        }
    }
}

@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), content = content)

data class ChartSeries(val points: List<Pair<Double, Double>>, val color: Color, val dots: Boolean = false, val dashed: Boolean = false, val width: Float = 3f)

/** Lightweight line chart with optional target line and shaded band. */
@Composable
fun LineChart(series: List<ChartSeries>, target: Double?, modifier: Modifier = Modifier, height: Dp = 220.dp, band: Pair<Double, Double>? = null,
              unit: String = "kg", emptyText: String = "Add a few weigh-ins to see your chart", markers: List<Double> = emptyList()) {
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val all = series.flatMap { it.points }
    if (all.size < 2) {
        Box(modifier.fillMaxWidth().height(height / 2), contentAlignment = Alignment.Center) { Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = Muted) }
        return
    }
    val xs = all.map { it.first }; val ys = all.map { it.second } + listOfNotNull(target) + (band?.toList() ?: emptyList())
    val minX = xs.min(); val maxX = xs.max().let { if (it == minX) it + 1 else it }
    val pad = (ys.max() - ys.min()) * 0.1 + 0.3
    val minY = ys.min() - pad; val maxY = ys.max() + pad
    val markerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Column(modifier) {
        Text("${f1(maxY)} $unit", fontSize = 10.sp, color = Muted)
        Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 4.dp)) {
            fun px(x: Double) = ((x - minX) / (maxX - minX) * size.width).toFloat()
            fun py(y: Double) = (size.height - (y - minY) / (maxY - minY) * size.height).toFloat()
            if (band != null) drawRect(OneUi.Green.copy(alpha = 0.10f), Offset(0f, py(band.second)), Size(size.width, py(band.first) - py(band.second)))
            for (i in 0..3) { val y = size.height * i / 3f; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
            markers.forEach { mx -> if (mx in minX..maxX) drawLine(markerColor, Offset(px(mx), 0f), Offset(px(mx), size.height), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
            if (target != null) drawLine(OneUi.Green, Offset(0f, py(target)), Offset(size.width, py(target)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            for (s in series) {
                val pts = s.points.sortedBy { it.first }
                if (s.dots) pts.forEach { drawCircle(s.color, 6f, Offset(px(it.first), py(it.second))) }
                else if (pts.size > 1) {
                    val path = Path()
                    pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
                    drawPath(path, s.color, style = Stroke(s.width * density / 2f, cap = StrokeCap.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null))
                }
            }
        }
        Text("${f1(minY)} $unit", fontSize = 10.sp, color = Muted)
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun Legend(items: List<Pair<String, Color>>) {
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(5.dp))
                Text(t, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1)
            }
        }
    }
}

/** Big soft gradient used for the hero card. */
@Composable
fun heroBrush(): Brush = if (LocalDark.current)
    Brush.linearGradient(listOf(Color(0xFF1B3F9A), Color(0xFF3B2F8F), Color(0xFF0E5A66)))
else Brush.linearGradient(listOf(Color(0xFF2B6BF3), Color(0xFF6A55E0), Color(0xFF14A9C0)))

/** 24-hour time picker dialog (UK). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initialMinute: Int, title: String = "Time", onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val st = androidx.compose.material3.rememberTimePickerState(initialMinute / 60, initialMinute % 60, is24Hour = true)
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { androidx.compose.material3.TimePicker(st) },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { onPick(st.hour * 60 + st.minute) }) { Text("OK") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}

/** Tappable "Time 08:15" chip that opens the picker. */
@Composable
fun TimeChip(minute: Int, label: String = "Time", onChange: (Int) -> Unit) {
    var open by androidx.compose.runtime.remember { mutableStateOf(false) }
    Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { open = true }
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$label  ", style = MaterialTheme.typography.labelLarge, color = Muted)
        Text(uk.matty77o.leanline.data.Dates.time(minute), style = MaterialTheme.typography.titleMedium)
    }
    if (open) TimeDialog(minute, label, { open = false }) { onChange(it); open = false }
}


/**
 * Material 3 Expressive press: the thing you tap squashes slightly and springs back with a little bounce.
 * Respects "remove animations".
 */
fun Modifier.bouncyClick(onClick: () -> Unit): Modifier = this.composed {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scale by animateFloatAsState(if (pressed && !reduced) 0.95f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onClick() })
}
