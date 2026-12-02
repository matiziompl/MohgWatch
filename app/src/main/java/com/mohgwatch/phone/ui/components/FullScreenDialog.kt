package com.mohgwatch.phone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.mohgwatch.phone.ui.theme.LocalAppBackgroundBrush

/**
 * Full-screen dialog on the app's own opaque background. With a coloured background the theme surface is
 * translucent, so the screen underneath would show through.
 *
 * With targetSdk 35 Android draws the dialog window edge-to-edge, and a window that "fits system windows"
 * ended up shifted below the status bar with its bottom (the Save button) off screen. So the window covers the
 * whole screen and the content keeps clear of both system bars itself.
 */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
            }
        }
        val brush = LocalAppBackgroundBrush.current
        val background = if (brush != null) Modifier.background(brush) else Modifier.background(MaterialTheme.colorScheme.background)
        Box(Modifier.fillMaxSize().then(background).systemBarsPadding()) { content() }
    }
}
