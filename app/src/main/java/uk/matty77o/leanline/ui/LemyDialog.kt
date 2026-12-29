package uk.matty77o.leanline.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Which button slot a [DialogPill] sits in: the main action is filled, the other is soft. */
private val LocalPillMain = compositionLocalOf { true }

/**
 * Lemy's pop-up: a floating card that rises from the bottom (One UI style, easy to reach),
 * big rounded corners, a fine edge, and full-width pill buttons stacked under the content.
 * Same shape of call as Material's AlertDialog so every pop-up in the app uses it.
 */
@Composable
fun LemyDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(32.dp),
    properties: DialogProperties = DialogProperties(),
) {
    Dialog(onDismissRequest = onDismissRequest,
        properties = DialogProperties(dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val reduced = LocalReducedMotion.current
        val rise = remember { Animatable(if (reduced) 1f else 0f) }
        LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
        val outside = remember { MutableInteractionSource() }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .clickable(outside, null, enabled = properties.dismissOnClickOutside, onClick = onDismissRequest)
                .statusBarsPadding().navigationBarsPadding().imePadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            val maxH = maxHeight
            Column(
                modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxH)
                    .graphicsLayer {
                        alpha = rise.value.coerceIn(0f, 1f)
                        translationY = (1f - rise.value) * 60.dp.toPx()
                        val s = 0.96f + 0.04f * rise.value; scaleX = s; scaleY = s
                    }
                    .shadow(24.dp, shape, clip = false)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, glassEdge(), shape)
                    // Swallow taps on the card so they don't close it.
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 20.dp)
            ) {
                // A small grabber line, like the rest of the app's sheets.
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)))
                Spacer(Modifier.height(18.dp))
                if (icon != null || title != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (icon != null) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center) {
                                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { icon() }
                            }
                            Spacer(Modifier.size(14.dp))
                        }
                        if (title != null) Box(Modifier.weight(1f)) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                                ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)) { title() }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                if (text != null) Box(Modifier.weight(1f, fill = false)) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalPillMain provides true) { confirmButton() }
                    if (dismissButton != null) CompositionLocalProvider(LocalPillMain provides false) { dismissButton() }
                }
            }
        }
    }
}

/**
 * A full-width pill button for [LemyDialog]. Filled in the main slot, soft in the other;
 * red when it deletes something. Accepts (and ignores) the old button styling arguments.
 */
@Composable
fun DialogPill(
    danger: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val main = LocalPillMain.current
    val bg = when {
        danger && main -> cs.error
        danger -> cs.error.copy(alpha = 0.14f)
        main -> cs.primary
        else -> cs.surfaceVariant
    }
    val fg = when {
        danger && main -> cs.onError
        danger -> cs.error
        main -> cs.onPrimary
        else -> cs.onSurface
    }
    Row(
        modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(50)).background(bg)
            .then(if (enabled) Modifier.bouncyClick(onClick) else Modifier)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = fg)) { content() }
        }
    }
}

