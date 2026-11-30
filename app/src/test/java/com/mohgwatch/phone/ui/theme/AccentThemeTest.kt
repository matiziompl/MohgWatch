package com.mohgwatch.phone.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.LogBgColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test fun `match background takes a coloured background hue`() {
        assertEquals(AppTheme.ORANGE, resolveAccentTheme(AppTheme.MATCH_BACKGROUND, AppTheme.BLUE, LogBgColor.ORANGE))
        assertEquals(AppTheme.PURPLE, resolveAccentTheme(AppTheme.MATCH_BACKGROUND, AppTheme.TEAL, LogBgColor.VAPOR))
    }

    @Test fun `match background follows the primary colour on neutral backgrounds`() {
        listOf(LogBgColor.DEFAULT, LogBgColor.WHITE, LogBgColor.GRAY, LogBgColor.MONOCHROME).forEach { bg ->
            assertEquals(bg.name, AppTheme.BLUE, resolveAccentTheme(AppTheme.MATCH_BACKGROUND, AppTheme.BLUE, bg))
        }
        // Primary itself matching a neutral background resolves to a concrete theme.
        assertEquals(AppTheme.MONOCHROME, resolveAccentTheme(AppTheme.MATCH_BACKGROUND, AppTheme.MATCH_BACKGROUND, LogBgColor.WHITE))
    }

    @Test fun `explicit accent is kept`() {
        assertEquals(AppTheme.AMBER, resolveAccentTheme(AppTheme.AMBER, AppTheme.BLUE, LogBgColor.ORANGE))
    }

    @Test fun `accent roles stay readable in every theme, light and dark`() {
        AppTheme.entries.mapNotNull { theme -> listOf(false, true).map { dark -> Triple(theme, dark, themeSwatch(theme, dark)) } }
            .flatten().filter { it.third != null }.forEach { (theme, dark, swatch) ->
                val scheme = (if (dark) darkColorScheme() else lightColorScheme()).withAccent(swatch!!, dark)
                val label = "$theme dark=$dark"
                assertTrue("$label secondaryContainer", contrast(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5f)
                assertTrue("$label tertiaryContainer", contrast(scheme.onTertiaryContainer, scheme.tertiaryContainer) >= 4.5f)
                assertTrue("$label secondary", contrast(scheme.onSecondary, scheme.secondary) >= 4.5f)
            }
    }
}
