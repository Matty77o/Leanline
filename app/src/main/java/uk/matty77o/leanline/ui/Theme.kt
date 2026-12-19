package uk.matty77o.leanline.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

/** Samsung One UI-inspired palette: near-white / true-black backgrounds, raised cards, Samsung blue accents. */
object OneUi {
    val Blue = Color(0xFF3E91FF)
    val BlueDark = Color(0xFF2C7CF6)
    val Green = Color(0xFF2EB872)
    val Orange = Color(0xFFFF9F2E)
    val Red = Color(0xFFF2545B)
    val Purple = Color(0xFF8C6CF2)
    val Teal = Color(0xFF1FB5C9)
    val Pink = Color(0xFFE85C9C)
    val Amber = Color(0xFFF5B92E)
}

val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalDark = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = OneUi.BlueDark, onPrimary = Color.White,
    background = Color(0xFFF3F4F8), onBackground = Color(0xFF111111),
    surface = Color.White, onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEDEDF0), onSurfaceVariant = Color(0xFF6B6B70),
    secondaryContainer = Color(0xFFE3EEFF), onSecondaryContainer = Color(0xFF0B3C8C),
    error = OneUi.Red, outline = Color(0xFFDADADF)
)
private val DarkColors = darkColorScheme(
    primary = OneUi.Blue, onPrimary = Color.White,
    background = Color(0xFF010101), onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF171717), onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF252528), onSurfaceVariant = Color(0xFF9A9AA0),
    secondaryContainer = Color(0xFF13305C), onSecondaryContainer = Color(0xFFD5E5FF),
    error = OneUi.Red, outline = Color(0xFF333338)
)

// Expressive type: heavier headlines and titles so numbers and headings pop.
private val Type = Typography(
    displaySmall = TextStyle(fontSize = 38.sp, fontWeight = FontWeight.Medium, lineHeight = 44.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

/** Material 3 Expressive shapes: rounder everywhere, to sit with One UI 9.5's pills. */
private val ExpressiveShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(36.dp)
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LeanTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val reduced = remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    CompositionLocalProvider(LocalReducedMotion provides reduced, LocalDark provides dark) {
        // Material 3 Expressive: expressive (springy) motion, rounder shapes and bolder type, on One UI 9.5 colours.
        androidx.compose.material3.MaterialExpressiveTheme(colorScheme = if (dark) DarkColors else LightColors, typography = Type,
            shapes = ExpressiveShapes, motionScheme = androidx.compose.material3.MotionScheme.expressive(), content = content)
    }
}
