package com.mohgwatch.phone.ui.theme

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.ThemeMode
import com.mohgwatch.phone.widget.WidgetThemeHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Pins the exact colours of every theme the user can choose. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeColorsTest {
    /** Shades 400, 500, 600, 700, then the light and dark swatch. */
    private val expected = mapOf(
        AppTheme.TEAL to listOf(0xFF2DD4BF, 0xFF0D9488, 0xFF0F766E, 0xFF115E59, 0xFF0F766E, 0xFF2DD4BF),
        AppTheme.BLUE to listOf(0xFF60A5FA, 0xFF3B82F6, 0xFF2563EB, 0xFF1D4ED8, 0xFF2563EB, 0xFF60A5FA),
        AppTheme.RED to listOf(0xFFF87171, 0xFFEF4444, 0xFFDC2626, 0xFFB91C1C, 0xFFDC2626, 0xFFF87171),
        AppTheme.GREEN to listOf(0xFF4ADE80, 0xFF22C55E, 0xFF16A34A, 0xFF15803D, 0xFF16A34A, 0xFF4ADE80),
        AppTheme.PURPLE to listOf(0xFFC084FC, 0xFFA855F7, 0xFF9333EA, 0xFF7E22CE, 0xFF9333EA, 0xFFC084FC),
        AppTheme.ORANGE to listOf(0xFFFB923C, 0xFFF97316, 0xFFEA580C, 0xFFC2410C, 0xFFEA580C, 0xFFFB923C),
        AppTheme.PINK to listOf(0xFFF472B6, 0xFFEC4899, 0xFFDB2777, 0xFFBE185D, 0xFFDB2777, 0xFFF472B6),
        AppTheme.AMBER to listOf(0xFFFBBF24, 0xFFF59E0B, 0xFFD97706, 0xFFB45309, 0xFFD97706, 0xFFFBBF24),
        AppTheme.CYAN to listOf(0xFF22D3EE, 0xFF06B6D4, 0xFF0891B2, 0xFF0E7490, 0xFF0891B2, 0xFF22D3EE),
        AppTheme.MONOCHROME to listOf(0xFFA3A3A3, 0xFF737373, 0xFF525252, 0xFF404040, 0xFF404040, 0xFFA3A3A3),
        AppTheme.GRAY to listOf(0xFF9CA3AF, 0xFF6B7280, 0xFF4B5563, 0xFF374151, 0xFF4B5563, 0xFF9CA3AF),
        AppTheme.LIGHT_GRAY to listOf(0xFFCBD5E1, 0xFF94A3B8, 0xFF64748B, 0xFF475569, 0xFF475569, 0xFFCBD5E1),
        AppTheme.BLACK to listOf(0xFF262626, 0xFF171717, 0xFF0A0A0A, 0xFF000000, 0xFF000000, 0xFFE5E7EB)
    )

    private fun expected(theme: AppTheme) = expected.getOrElse(theme) { expected.getValue(AppTheme.TEAL) }.map { Color(it) }

    private fun scheme(theme: AppTheme, mode: ThemeMode): ColorScheme {
        lateinit var scheme: ColorScheme
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            controller.get().setContent {
                MohgWatchTheme(appTheme = theme, themeMode = mode) { scheme = MaterialTheme.colorScheme }
            }
        }
        return scheme
    }

    @Test fun `the phone scheme keeps the shades of every theme`() {
        for (theme in AppTheme.entries) {
            val (c400, c500, c600, c700) = expected(theme)
            val light = scheme(theme, ThemeMode.LIGHT)
            assertEquals("$theme light", listOf(c600, c400, c700), listOf(light.primary, light.primaryContainer, light.onPrimaryContainer))
            val dark = scheme(theme, ThemeMode.DARK)
            assertEquals("$theme dark", listOf(c500, c700, c400), listOf(dark.primary, dark.primaryContainer, dark.onPrimaryContainer))
        }
    }

    @Test fun `swatches and widgets show the same light and dark colour`() {
        val app = RuntimeEnvironment.getApplication()
        for (dark in listOf(false, true)) {
            val context = app.createConfigurationContext(Configuration().apply {
                uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            })
            for (theme in AppTheme.entries) {
                val color = expected(theme)[if (dark) 5 else 4]
                val derived = theme == AppTheme.MATCH_BACKGROUND || theme == AppTheme.MATCH_GLUCOSE
                assertEquals("$theme dark=$dark", if (derived) null else color, themeSwatch(theme, dark))
                assertEquals("$theme widget dark=$dark", color, WidgetThemeHelper.primary(theme).getColor(context))
            }
        }
    }
}
