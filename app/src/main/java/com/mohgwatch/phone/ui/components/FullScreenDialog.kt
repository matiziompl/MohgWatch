package com.mohgwatch.phone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohgwatch.phone.ui.theme.LocalAppBackgroundBrush

/**
 * Full-screen dialog on the app's own opaque background. With a coloured background the theme surface is
 * translucent, so the screen underneath would show through.
 */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val brush = LocalAppBackgroundBrush.current
        val background = if (brush != null) Modifier.background(brush) else Modifier.background(MaterialTheme.colorScheme.background)
        // The window reaches under the gesture/navigation bar (edge-to-edge), so bottom buttons need its inset.
        Box(Modifier.fillMaxSize().then(background).navigationBarsPadding()) { content() }
    }
}
