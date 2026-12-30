package com.mohgwatch.phone.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.WidgetBgColor
import com.mohgwatch.phone.ui.theme.themeSwatch

object WidgetThemeHelper {

    fun surface(mode: WidgetBgColor): ColorProvider =
        ColorProvider(day = surfaceColor(mode, isDark = false), night = surfaceColor(mode, isDark = true))

    fun surfaceColor(mode: WidgetBgColor, isDark: Boolean): Color = when (mode) {
        WidgetBgColor.SYSTEM -> if (isDark) Color(0xFF121318) else Color(0xFFF9F8FE)
        WidgetBgColor.LIGHT -> Color(0xFFF9F8FE)
        WidgetBgColor.DARK -> Color(0xFF121318)
        WidgetBgColor.LIGHT_GRAY -> if (isDark) Color(0xFF475569) else Color(0xFFF1F5F9)
        WidgetBgColor.GRAY -> if (isDark) Color(0xFF242424) else Color(0xFFE5E7EB)
        WidgetBgColor.DARK_GRAY -> if (isDark) Color(0xFF1E293B) else Color(0xFF334155)
        WidgetBgColor.ORANGE -> if (isDark) Color(0xFF431407) else Color(0xFFFFEDD5)
        WidgetBgColor.LIGHT_BLUE -> if (isDark) Color(0xFF082F49) else Color(0xFFE0F2FE)
        WidgetBgColor.MONOCHROME -> if (isDark) Color(0xFF111827) else Color(0xFFF3F4F6)
        WidgetBgColor.PURPLE -> if (isDark) Color(0xFF3B0764) else Color(0xFFF3E8FF)
        WidgetBgColor.DARK_GREEN -> if (isDark) Color(0xFF052E16) else Color(0xFFDCFCE7)
        WidgetBgColor.CRIMSON -> if (isDark) Color(0xFF4C0519) else Color(0xFFFFE4E6)
        WidgetBgColor.VAPOR -> if (isDark) Color(0xFF350035) else Color(0xFFFAE8FF)
        WidgetBgColor.TIDE -> if (isDark) Color(0xFF042F2E) else Color(0xFFCCFBF1)
        WidgetBgColor.PULSE -> if (isDark) Color(0xFF2E1065) else Color(0xFFEDE9FE)
        WidgetBgColor.ACID -> if (isDark) Color(0xFF1F2405) else Color(0xFFFEF9C3)
    }
    fun onSurface(mode: WidgetBgColor): ColorProvider = when (mode) {
        WidgetBgColor.LIGHT -> ColorProvider(Color(0xFF111827))
        WidgetBgColor.DARK -> ColorProvider(Color(0xFFF9FAFB))
        WidgetBgColor.SYSTEM -> ColorProvider(day = Color(0xFF111827), night = Color(0xFFF9FAFB))
        WidgetBgColor.LIGHT_GRAY -> ColorProvider(day = Color(0xFF0F172A), night = Color(0xFFF8FAFC))
        WidgetBgColor.GRAY -> ColorProvider(day = Color(0xFF111827), night = Color(0xFFF9FAFB))
        WidgetBgColor.DARK_GRAY -> ColorProvider(day = Color(0xFFF8FAFC), night = Color(0xFFF1F5F9))
        WidgetBgColor.ORANGE -> ColorProvider(day = Color(0xFF431407), night = Color(0xFFFFEDD5))
        WidgetBgColor.LIGHT_BLUE -> ColorProvider(day = Color(0xFF082F49), night = Color(0xFFE0F2FE))
        WidgetBgColor.MONOCHROME -> ColorProvider(day = Color(0xFF111827), night = Color(0xFFF9FAFB))
        WidgetBgColor.PURPLE -> ColorProvider(day = Color(0xFF3B0764), night = Color(0xFFF3E8FF))
        WidgetBgColor.DARK_GREEN -> ColorProvider(day = Color(0xFF052E16), night = Color(0xFFDCFCE7))
        WidgetBgColor.CRIMSON -> ColorProvider(day = Color(0xFF4C0519), night = Color(0xFFFFE4E6))
        WidgetBgColor.VAPOR -> ColorProvider(day = Color(0xFF350035), night = Color(0xFFFAE8FF))
        WidgetBgColor.TIDE -> ColorProvider(day = Color(0xFF042F2E), night = Color(0xFFCCFBF1))
        WidgetBgColor.PULSE -> ColorProvider(day = Color(0xFF2E1065), night = Color(0xFFEDE9FE))
        WidgetBgColor.ACID -> ColorProvider(day = Color(0xFF1F2405), night = Color(0xFFFEF9C3))
    }

    /** The derived MATCH_* options have no swatch of their own and use the default one here. */
    fun primary(theme: AppTheme): ColorProvider {
        val concrete = theme.takeIf { themeSwatch(it, false) != null } ?: AppTheme.DEFAULT
        return ColorProvider(day = themeSwatch(concrete, false)!!, night = themeSwatch(concrete, true)!!)
    }

    fun primary(theme: AppTheme, reading: GlucoseReading?, settings: UserSettings): ColorProvider {
        return if (theme == AppTheme.MATCH_GLUCOSE) {
            glucoseColor(reading, settings)
        } else {
            primary(theme)
        }
    }

    fun inactiveSlot(mode: WidgetBgColor): ColorProvider = when (mode) {
        WidgetBgColor.LIGHT -> ColorProvider(Color(0xFFE5E7EB))
        WidgetBgColor.DARK -> ColorProvider(Color(0xFF2E333D))
        WidgetBgColor.SYSTEM -> ColorProvider(day = Color(0xFFE5E7EB), night = Color(0xFF2E333D))
        WidgetBgColor.LIGHT_GRAY -> ColorProvider(day = Color(0xFFCBD5E1), night = Color(0xFF334155))
        WidgetBgColor.DARK_GRAY -> ColorProvider(day = Color(0xFF475569), night = Color(0xFF0F172A))
        else -> ColorProvider(day = Color(0x33000000), night = Color(0x33FFFFFF))
    }

    fun glucoseColor(reading: GlucoseReading?, settings: UserSettings): ColorProvider {
        if (reading == null) return ColorProvider(Color(0xFF9CA3AF))
        return when (settings.widgetGlucoseColor) {
            "theme" -> onSurface(settings.widgetBgColor)
            "light" -> ColorProvider(Color(0xFFFFFFFF))
            "dark" -> ColorProvider(Color(0xFF111827))
            "light_gray" -> ColorProvider(day = Color(0xFF64748B), night = Color(0xFFCBD5E1))
            "gray" -> ColorProvider(Color(0xFF9CA3AF))
            "dark_gray" -> ColorProvider(day = Color(0xFF334155), night = Color(0xFF64748B))
            "primary" -> primary(settings.widgetPrimaryTheme)
            "blue" -> primary(AppTheme.BLUE)
            "green" -> primary(AppTheme.GREEN)
            "amber" -> primary(AppTheme.AMBER)
            "purple" -> primary(AppTheme.PURPLE)
            "red" -> primary(AppTheme.RED)
            else -> {
                val v = reading.value
                when {
                    v < settings.lowThreshold -> ColorProvider(Color(0xFFEF4444)) // Red
                    v > settings.veryHighThreshold -> ColorProvider(Color(0xFFDC2626)) // Dark Red
                    v > settings.highThreshold -> ColorProvider(Color(0xFFF59E0B)) // Amber/Yellow
                    else -> ColorProvider(Color(0xFF10B981)) // Green
                }
            }
        }
    }
}
