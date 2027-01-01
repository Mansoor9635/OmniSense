package com.omnisense.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omnisense.core.designsystem.OmniTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Single app-wide floating toast/snackbar controller.
 * Replaces any currently visible toast before showing the next so messages never queue up.
 */
@Stable
class OmniToastController(
    val hostState: SnackbarHostState,
    private val scope: CoroutineScope,
) {
    fun show(
        message: String,
        actionLabel: String? = null,
        duration: SnackbarDuration = SnackbarDuration.Short,
        onAction: (() -> Unit)? = null,
    ) {
        scope.launch {
            hostState.currentSnackbarData?.dismiss()
            val result = hostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = duration,
                withDismissAction = false,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction?.invoke()
            }
        }
    }
}

val LocalOmniToast = staticCompositionLocalOf<OmniToastController?> { null }

/**
 * Optical Depth 2.0 styled floating pill toast host.
 */
@Composable
fun OmniToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .widthIn(max = 520.dp),
    ) { data ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = OmniTheme.radii.card,
            color = c.elevatedSurface,
            border = BorderStroke(
                width = 1.dp,
                color = if (c.isDark) c.outline.copy(alpha = 0.65f) else c.divider,
            ),
            shadowElevation = if (c.isDark) 6.dp else 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = if (data.visuals.actionLabel != null) 8.dp else 16.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                val actionLabel = data.visuals.actionLabel
                if (actionLabel != null) {
                    TextButton(onClick = { data.performAction() }) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (c.isDark) c.accentHighlight else c.accent,
                        )
                    }
                }
            }
        }
    }
}
