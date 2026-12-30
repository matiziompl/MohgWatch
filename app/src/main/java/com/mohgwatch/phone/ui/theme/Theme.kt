package com.mohgwatch.phone.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView

import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.LogBgColor
import com.mohgwatch.core.model.ThemeMode

private fun createDarkColorScheme(primary: Color, primaryContainer: Color, onPrimaryContainer: Color): ColorScheme {
    return darkColorScheme(
        primary = primary,
        onPrimary = TextPrimaryDark,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Indigo500,
        onSecondary = TextPrimaryDark,
        secondaryContainer = Indigo600,
        onSecondaryContainer = Indigo400,
        background = DarkBg,
        onBackground = TextPrimaryDark,
        surface = DarkSurface,
        onSurface = TextPrimaryDark,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = TextSecondaryDark,
        error = ErrorRed,
        onError = TextPrimaryDark,
        outline = TextTertiaryDark,
        outlineVariant = DarkSurfaceVariant
    )
}

private fun createLightColorScheme(primary: Color, primaryContainer: Color, onPrimaryContainer: Color): ColorScheme {
    return lightColorScheme(
        primary = primary,
        onPrimary = TextPrimaryLight,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Indigo500,
        onSecondary = TextPrimaryLight,
        secondaryContainer = Indigo400,
        onSecondaryContainer = Indigo600,
        background = LightBg,
        onBackground = TextPrimaryLight,
        surface = LightSurface,
        onSurface = TextPrimaryLight,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = TextSecondaryLight,
        error = ErrorRed,
        onError = TextPrimaryLight,
        outline = TextTertiaryLight,
        outlineVariant = LightSurfaceVariant
    )
}

val LocalAppBackgroundBrush = compositionLocalOf<Brush?> { null }

/** Theme that a background colour lends its hue to (used by "Uzależnij od koloru tła"). */
internal fun matchBackground(background: LogBgColor): AppTheme = when (background) {
    LogBgColor.ORANGE -> AppTheme.ORANGE
    LogBgColor.LIGHT_BLUE, LogBgColor.TIDE -> AppTheme.CYAN
    LogBgColor.PURPLE, LogBgColor.VAPOR, LogBgColor.PULSE -> AppTheme.PURPLE
    LogBgColor.DARK_GREEN, LogBgColor.ACID -> AppTheme.GREEN
    LogBgColor.CRIMSON -> AppTheme.RED
    LogBgColor.MONOCHROME, LogBgColor.GRAY, LogBgColor.WHITE -> AppTheme.MONOCHROME
    else -> AppTheme.DEFAULT
}

internal fun resolvePrimaryTheme(appTheme: AppTheme, background: LogBgColor): AppTheme =
    if (appTheme == AppTheme.MATCH_BACKGROUND) matchBackground(background) else appTheme

/** Coloured backgrounds lend the accent their hue; neutral ones let it follow the primary colour. */
internal fun resolveAccentTheme(accent: AppTheme, appTheme: AppTheme, background: LogBgColor): AppTheme {
    if (accent != AppTheme.MATCH_BACKGROUND && accent != AppTheme.MATCH_GLUCOSE) return accent
    val fromBackground = matchBackground(background)
    return if (fromBackground == AppTheme.MONOCHROME || fromBackground == AppTheme.DEFAULT) {
        resolvePrimaryTheme(appTheme, background).takeUnless { it == AppTheme.MATCH_GLUCOSE } ?: AppTheme.DEFAULT
    } else fromBackground
}

/** Shades of one theme from light to dark; the swatches are what the user sees when picking a colour. */
private class Palette(
    val c400: Color, val c500: Color, val c600: Color, val c700: Color,
    val lightSwatch: Color = c600, val darkSwatch: Color = c400
)

private fun palette(theme: AppTheme): Palette = when (theme) {
    AppTheme.DEFAULT, AppTheme.TEAL, AppTheme.MATCH_BACKGROUND, AppTheme.MATCH_GLUCOSE ->
        Palette(Color(0xFF2DD4BF), Color(0xFF0D9488), Color(0xFF0F766E), Color(0xFF115E59))
    AppTheme.BLUE -> Palette(Color(0xFF60A5FA), Color(0xFF3B82F6), Color(0xFF2563EB), Color(0xFF1D4ED8))
    AppTheme.RED -> Palette(Color(0xFFF87171), Color(0xFFEF4444), Color(0xFFDC2626), Color(0xFFB91C1C))
    AppTheme.GREEN -> Palette(Color(0xFF4ADE80), Green500, Color(0xFF16A34A), Color(0xFF15803D))
    AppTheme.PURPLE -> Palette(Color(0xFFC084FC), Color(0xFFA855F7), Color(0xFF9333EA), Color(0xFF7E22CE))
    AppTheme.ORANGE -> Palette(Color(0xFFFB923C), Color(0xFFF97316), Color(0xFFEA580C), Color(0xFFC2410C))
    AppTheme.PINK -> Palette(Color(0xFFF472B6), Color(0xFFEC4899), Color(0xFFDB2777), Color(0xFFBE185D))
    AppTheme.AMBER -> Palette(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFFB45309))
    AppTheme.CYAN -> Palette(Color(0xFF22D3EE), Color(0xFF06B6D4), Color(0xFF0891B2), Color(0xFF0E7490))
    AppTheme.MONOCHROME -> Palette(Color(0xFFA3A3A3), Color(0xFF737373), Color(0xFF525252), Color(0xFF404040), lightSwatch = Color(0xFF404040))
    AppTheme.GRAY -> Palette(Color(0xFF9CA3AF), Color(0xFF6B7280), Color(0xFF4B5563), Color(0xFF374151))
    AppTheme.LIGHT_GRAY -> Palette(Color(0xFFCBD5E1), Color(0xFF94A3B8), Color(0xFF64748B), Color(0xFF475569), lightSwatch = Color(0xFF475569))
    AppTheme.BLACK -> Palette(Color(0xFF262626), Color(0xFF171717), Color(0xFF0A0A0A), Color(0xFF000000), lightSwatch = Color(0xFF000000), darkSwatch = Color(0xFFE5E7EB))
}

/** Visible swatch of a concrete theme in light or dark mode; null for the derived MATCH_* options. */
fun themeSwatch(theme: AppTheme, isDark: Boolean): Color? =
    if (theme == AppTheme.MATCH_BACKGROUND || theme == AppTheme.MATCH_GLUCOSE) null
    else palette(theme).run { if (isDark) darkSwatch else lightSwatch }

private fun contrast(a: Color, b: Color): Float {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05f) / (dark + 0.05f)
}

/** Whichever of white or the app's dark text reads better on [background]. */
internal fun readableOn(background: Color): Color =
    if (contrast(Color.White, background) >= contrast(TextPrimaryLight, background)) Color.White else TextPrimaryLight

/**
 * Accent roles: secondaryContainer is a soft tint (resting tonal buttons, selected chips, navigation
 * indicator) and tertiaryContainer the full colour (active state, e.g. a running snooze).
 */
internal fun ColorScheme.withAccent(base: Color, isDark: Boolean): ColorScheme {
    val soft = if (isDark) lerp(base, Color.Black, 0.6f) else lerp(base, Color.White, 0.78f)
    val onSoft = if (isDark) lerp(base, Color.White, 0.55f) else lerp(base, Color.Black, 0.55f)
    return copy(
        secondary = base, onSecondary = readableOn(base),
        secondaryContainer = soft, onSecondaryContainer = onSoft,
        tertiary = base, onTertiary = readableOn(base),
        tertiaryContainer = base, onTertiaryContainer = readableOn(base)
    )
}

@Composable
fun MohgWatchTheme(
    appTheme: AppTheme = AppTheme.DEFAULT,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    logBackgroundColor: LogBgColor = LogBgColor.DEFAULT,
    accentTheme: AppTheme = AppTheme.MATCH_BACKGROUND,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = palette(resolvePrimaryTheme(appTheme, logBackgroundColor)).run {
        if (darkTheme) createDarkColorScheme(c500, c700, c400) else createLightColorScheme(c600, c400, c700)
    }

    val backgroundBrush = when (logBackgroundColor) {
        LogBgColor.DEFAULT -> null
        LogBgColor.WHITE -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF1E1E1E), Color(0xFF121212))) else Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF5F5F5)))
        LogBgColor.GRAY -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF2D2D2D), Color(0xFF1E1E1E))) else Brush.linearGradient(listOf(Color(0xFFF0F0F0), Color(0xFFE0E0E0)))
        LogBgColor.ORANGE -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF4A2B0F), Color(0xFF2D1908))) else Brush.linearGradient(listOf(Color(0xFFFFB74D), Color(0xFFF57C00)))
        LogBgColor.LIGHT_BLUE -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF0D253F), Color(0xFF061320))) else Brush.linearGradient(listOf(Color(0xFF81D4FA), Color(0xFF0288D1)))
        LogBgColor.MONOCHROME -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF212121), Color(0xFF000000))) else Brush.linearGradient(listOf(Color(0xFFE0E0E0), Color(0xFF9E9E9E)))
        LogBgColor.PURPLE -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF311B42), Color(0xFF190C23))) else Brush.linearGradient(listOf(Color(0xFFCE93D8), Color(0xFF8E24AA)))
        LogBgColor.DARK_GREEN -> if (darkTheme) Brush.linearGradient(listOf(Color(0xFF1B3A22), Color(0xFF0D1C10))) else Brush.linearGradient(listOf(Color(0xFFA5D6A7), Color(0xFF388E3C)))
        LogBgColor.CRIMSON -> Brush.linearGradient(listOf(Color(0xFFFF0054), Color(0xFF130008)))
        LogBgColor.VAPOR -> Brush.linearGradient(listOf(Color(0xFFFF10F0), Color(0xFF130013)))
        LogBgColor.TIDE -> Brush.linearGradient(listOf(Color(0xFF00D4FF), Color(0xFF001419)))
        LogBgColor.PULSE -> Brush.linearGradient(listOf(Color(0xFF7000FF), Color(0xFF07001A)))
        LogBgColor.ACID -> Brush.linearGradient(listOf(Color(0xFFCBFF00), Color(0xFF0C1100)))
    }

    val accent = themeSwatch(resolveAccentTheme(accentTheme, appTheme, logBackgroundColor), darkTheme)
        ?: themeSwatch(AppTheme.DEFAULT, darkTheme)!!
    val accentScheme = colorScheme.withAccent(accent, darkTheme)

    val finalColorScheme = if (logBackgroundColor != LogBgColor.DEFAULT) {
        accentScheme.copy(
            background = Color.Transparent,
            surface = if (darkTheme) Color(0x80000000) else Color(0xCCFFFFFF)
        )
    } else accentScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = finalColorScheme.background.toArgb()
                androidx.core.view.WindowInsetsControllerCompat(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalAppBackgroundBrush provides backgroundBrush) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = MohgWatchTypography,
            content = content
        )
    }
}
