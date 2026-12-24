package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing

// `elevationDialog` of the design. Drawn by Compose, so it looks the same wherever the message is on the screen.
private val DialogShadow =
    Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.24f), offset = DpOffset(0.dp, 8.dp))

/** Shows a message with an action until it is used or swiped away; returns what the gallery has to do. */
internal suspend fun SnackbarHostState.showRetry(
    message: String,
    retry: String,
): GalleryAction =
    when (showSnackbar(message, retry, duration = SnackbarDuration.Indefinite)) {
        SnackbarResult.ActionPerformed -> GalleryAction.Retry
        SnackbarResult.Dismissed -> GalleryAction.RefreshErrorDismissed
    }

/** Every snackbar of the screen (gallery.md, 3.4): the tokens of the design, swipe to dismiss. */
@Composable
internal fun GallerySnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(state, modifier) { data ->
        key(data) {
            SwipeToDismissBox(
                state = rememberSwipeToDismissBoxState(),
                backgroundContent = {},
                onDismiss = { data.dismiss() },
            ) { GallerySnackbar(data) }
        }
    }
}

@Composable
private fun GallerySnackbar(data: SnackbarData) {
    val shape = MaterialTheme.shapes.medium
    Snackbar(
        modifier =
            Modifier
                .padding(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    bottom = Spacing.sm,
                ).dropShadow(shape, DialogShadow)
                // The shadow of the Material surface is cut off: only the one of the design is drawn.
                .clip(shape),
        shape = shape,
        containerColor = AppTheme.extraColors.surfaceElevated,
        contentColor = MaterialTheme.colorScheme.onSurface,
        action = {
            data.visuals.actionLabel?.let { label ->
                TextButton(onClick = data::performAction) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = AppTheme.extraColors.textAction)
                }
            }
        },
    ) {
        Text(
            text = data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            // Swiping away, for a screen reader: an action of the node that it focuses.
            modifier =
                Modifier.semantics {
                    dismiss {
                        data.dismiss()
                        true
                    }
                },
        )
    }
}
