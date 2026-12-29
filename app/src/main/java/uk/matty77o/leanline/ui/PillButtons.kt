package uk.matty77o.leanline.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * Lemy 4.0 buttons (Material 3 Expressive style): every button is a pill that squishes into a softer
 * rounded square while pressed and springs back. They take the same arguments as Material's buttons,
 * so the whole app uses them. Old text-only buttons become small soft pills, so actions always look tappable.
 */

private enum class Kind { FILLED, TONAL, OUTLINE, SOFT }

@Composable
private fun MorphPill(
    kind: Kind, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: ButtonColors?,
    border: BorderStroke?, contentPadding: PaddingValues?, content: @Composable RowScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val squish = pressed && enabled && !reduced
    val radius by animateDpAsState(if (squish) 14.dp else 28.dp, spring(dampingRatio = 0.55f, stiffness = 700f), label = "radius")
    val scale by animateFloatAsState(if (squish) 0.95f else 1f, spring(dampingRatio = 0.5f, stiffness = 650f), label = "scale")
    val cs = MaterialTheme.colorScheme
    val (bg0, fg0) = when (kind) {
        Kind.FILLED -> cs.primary to cs.onPrimary
        Kind.TONAL -> cs.secondaryContainer to cs.onSecondaryContainer
        Kind.OUTLINE -> Color.Transparent to cs.primary
        Kind.SOFT -> cs.primary.copy(alpha = 0.12f) to cs.primary
    }
    val bg = when {
        // An old text button with a custom colour (e.g. red for delete) becomes a soft pill in that colour.
        colors != null && kind == Kind.SOFT && colors.containerColor.alpha == 0f ->
            if (enabled) colors.contentColor.copy(alpha = 0.12f) else cs.onSurface.copy(alpha = 0.06f)
        colors != null -> if (enabled) colors.containerColor else colors.disabledContainerColor
        !enabled && kind != Kind.OUTLINE -> cs.onSurface.copy(alpha = 0.10f)
        else -> bg0
    }
    val fg = when {
        colors != null -> if (enabled) colors.contentColor else colors.disabledContentColor
        !enabled -> cs.onSurface.copy(alpha = 0.38f)
        else -> fg0
    }
    val shape = RoundedCornerShape(radius)
    val edge = border ?: if (kind == Kind.OUTLINE) BorderStroke(1.dp, if (enabled) cs.outline else cs.onSurface.copy(alpha = 0.12f)) else null
    Row(
        modifier
            .defaultMinSize(minHeight = if (kind == Kind.SOFT) 40.dp else 48.dp, minWidth = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(bg)
            .then(if (edge != null) Modifier.border(edge, shape) else Modifier)
            .clickable(src, ripple(color = fg), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(contentPadding ?: if (kind == Kind.SOFT) PaddingValues(horizontal = 16.dp, vertical = 8.dp) else PaddingValues(horizontal = 22.dp, vertical = 12.dp)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = fg)) { content() }
        }
    }
}

/** Main action: filled pill. Drop-in for Material's Button. */
@Composable
fun PillButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null,
               colors: ButtonColors? = null, elevation: ButtonElevation? = null, border: BorderStroke? = null,
               contentPadding: PaddingValues? = null, interactionSource: MutableInteractionSource? = null,
               content: @Composable RowScope.() -> Unit) =
    MorphPill(Kind.FILLED, onClick, modifier, enabled, colors, border, contentPadding, content)

/** Second action: soft tonal pill. Drop-in for FilledTonalButton. */
@Composable
fun TonalPillButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null,
                    colors: ButtonColors? = null, elevation: ButtonElevation? = null, border: BorderStroke? = null,
                    contentPadding: PaddingValues? = null, interactionSource: MutableInteractionSource? = null,
                    content: @Composable RowScope.() -> Unit) =
    MorphPill(Kind.TONAL, onClick, modifier, enabled, colors, border, contentPadding, content)

/** Outlined pill. Drop-in for OutlinedButton. */
@Composable
fun OutlinePillButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null,
                      colors: ButtonColors? = null, elevation: ButtonElevation? = null, border: BorderStroke? = null,
                      contentPadding: PaddingValues? = null, interactionSource: MutableInteractionSource? = null,
                      content: @Composable RowScope.() -> Unit) =
    MorphPill(Kind.OUTLINE, onClick, modifier, enabled, colors, border, contentPadding, content)

/** Small, soft pill for what used to be plain blue text buttons. Drop-in for TextButton. */
@Composable
fun SoftPillButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null,
                   colors: ButtonColors? = null, elevation: ButtonElevation? = null, border: BorderStroke? = null,
                   contentPadding: PaddingValues? = null, interactionSource: MutableInteractionSource? = null,
                   content: @Composable RowScope.() -> Unit) =
    MorphPill(Kind.SOFT, onClick, modifier, enabled, colors, border, contentPadding, content)
