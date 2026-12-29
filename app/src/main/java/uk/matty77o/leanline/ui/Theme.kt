package uk.matty77o.leanline.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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

// Lemy's own colours (used when wallpaper colours are off, or before Android 12).
private val LightColors = lightColorScheme(
    primary = Color(0xFF2B6BF3), onPrimary = Color.White, primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF00205F),
    secondaryContainer = Color(0xFFDDE5F9), onSecondaryContainer = Color(0xFF14233F), tertiary = Color(0xFF6D5BD0),
    background = Color(0xFFF1F3F9), onBackground = Color(0xFF14161B),
    surface = Color(0xFFF1F3F9), onSurface = Color(0xFF14161B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FD), surfaceContainer = Color(0xFFEDF0F7),
    surfaceContainerHigh = Color(0xFFE6EAF3), surfaceContainerHighest = Color(0xFFDFE4EF),
    surfaceVariant = Color(0xFFE6EAF3), onSurfaceVariant = Color(0xFF5D6472),
    error = OneUi.Red, outline = Color(0xFFD5DAE5), outlineVariant = Color(0xFFE3E7EF)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBFF), onPrimary = Color(0xFF002E7A), primaryContainer = Color(0xFF1D4BB5), onPrimaryContainer = Color(0xFFDCE6FF),
    secondaryContainer = Color(0xFF2A3550), onSecondaryContainer = Color(0xFFDDE5F9), tertiary = Color(0xFFC6BBFF),
    background = Color(0xFF0B0D12), onBackground = Color(0xFFE9ECF3),
    surface = Color(0xFF0B0D12), onSurface = Color(0xFFE9ECF3),
    surfaceContainerLowest = Color(0xFF07080B), surfaceContainerLow = Color(0xFF14171E), surfaceContainer = Color(0xFF181C24),
    surfaceContainerHigh = Color(0xFF222731), surfaceContainerHighest = Color(0xFF2C323D),
    surfaceVariant = Color(0xFF222731), onSurfaceVariant = Color(0xFF9EA6B5),
    error = OneUi.Red, outline = Color(0xFF353B47), outlineVariant = Color(0xFF2A2F39)
)

/** Android's own font where the phone has it (Google Sans Flex / Google Sans), otherwise the system font. */
private val Display = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans-flex"), FontWeight.Normal),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans-flex"), FontWeight.Medium),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans-flex"), FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans-flex"), FontWeight.Bold),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans"), FontWeight.Medium),
    androidx.compose.ui.text.font.Font(androidx.compose.ui.text.font.DeviceFontFamilyName("google-sans"), FontWeight.Bold),
)

// 3.0 type: big, tight, confident numbers and headings; calm body text.
private val Type = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontSize = 56.sp, fontWeight = FontWeight.SemiBold, lineHeight = 60.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontFamily = Display, fontSize = 46.sp, fontWeight = FontWeight.SemiBold, lineHeight = 50.sp, letterSpacing = (-1).sp),
    displaySmall = TextStyle(fontFamily = Display, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, lineHeight = 44.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = Display, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Display, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
)

/** Material 3 Expressive shapes: soft, generous corners. */
private val ExpressiveShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(40.dp)
)

/** Whether colours come from the wallpaper (Android 12+), set in Me → Look. On by default. */
object LookPrefs {
    fun wallpaper(ctx: android.content.Context) = ctx.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).getBoolean("wallpaper", true)
    fun setWallpaper(ctx: android.content.Context, on: Boolean) = ctx.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).edit().putBoolean("wallpaper", on).apply()
}
val LocalLookVersion = androidx.compose.runtime.compositionLocalOf { androidx.compose.runtime.mutableIntStateOf(0) }

@Composable
fun LeanTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val reduced = remember {
        // Tests (Robolectric) never settle with endless animations, so they run with motion off.
        android.os.Build.FINGERPRINT == "robolectric" ||
            runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val version = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val wallpaper = remember(version.intValue) { LookPrefs.wallpaper(ctx) }
    val base = if (wallpaper && android.os.Build.VERSION.SDK_INT >= 31 && android.os.Build.FINGERPRINT != "robolectric") {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
    } else if (dark) DarkColors else LightColors
    // Calm tinted background, cards a step lighter (light) or raised (dark): tonal layers instead of borders.
    val scheme0 = base.copy(
        background = if (dark) base.surfaceContainerLowest else base.surfaceContainer,
        surface = if (dark) base.surfaceContainer else base.surfaceContainerLowest,
        surfaceVariant = if (dark) base.surfaceContainerHighest else base.surfaceContainerHigh)
    // Plus: seasonal colours for the feast days this phone celebrates (Christmas red and green, Eid teal and gold…).
    val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
    val seasonOn = remember(version.intValue) { SeasonTheme.on(ctx) }
    val season = remember(plus, seasonOn) { if (plus && seasonOn) uk.matty77o.leanline.engine.Seasons.now() else null }
    val scheme = season?.let { SeasonTheme.apply(scheme0, it, dark) } ?: scheme0
    CompositionLocalProvider(LocalReducedMotion provides reduced, LocalDark provides dark, LocalLookVersion provides version) {
        MaterialTheme(colorScheme = scheme, typography = Type, shapes = ExpressiveShapes) {
            // Text with no colour of its own follows the theme (it was black in dark mode).
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}


/** Plus: the app's seasonal colours. On by default once you have Plus; switch off in Me → Appearance. */
object SeasonTheme {
    fun on(ctx: android.content.Context) = ctx.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).getBoolean("season_theme", true)
    fun set(ctx: android.content.Context, v: Boolean) = ctx.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).edit().putBoolean("season_theme", v).apply()

    private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

    /** Swaps the accent colours for the season's, keeping text readable in light and dark mode. */
    fun apply(s: androidx.compose.material3.ColorScheme, season: uk.matty77o.leanline.engine.Seasons.Season, dark: Boolean): androidx.compose.material3.ColorScheme {
        val p = Color(0xFF000000 or season.primary.toLong()); val q = Color(0xFF000000 or season.second.toLong())
        val w = Color.White; val k = Color.Black
        return if (dark) s.copy(
            primary = mix(p, w, 0.45f), onPrimary = mix(p, k, 0.7f), primaryContainer = mix(p, k, 0.45f), onPrimaryContainer = mix(p, w, 0.85f),
            secondary = mix(q, w, 0.45f), onSecondary = mix(q, k, 0.7f), secondaryContainer = mix(q, k, 0.5f), onSecondaryContainer = mix(q, w, 0.85f),
            tertiary = mix(q, w, 0.35f), background = mix(s.background, p, 0.06f), surface = mix(s.surface, p, 0.05f))
        else s.copy(
            primary = p, onPrimary = w, primaryContainer = mix(p, w, 0.82f), onPrimaryContainer = mix(p, k, 0.55f),
            secondary = q, onSecondary = w, secondaryContainer = mix(q, w, 0.8f), onSecondaryContainer = mix(q, k, 0.55f),
            tertiary = q, background = mix(s.background, p, 0.05f), surface = s.surface)
    }
}
