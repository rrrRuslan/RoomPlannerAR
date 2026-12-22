package com.roomplannerar.feature.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing

/** A tap outside never closes the dialog; Back is routed to "Later" through `onDismissRequest`. */
internal val SoftUpdateDialogProperties =
    DialogProperties(
        dismissOnBackPress = true,
        dismissOnClickOutside = false,
        usePlatformDefaultWidth = false,
        // The scrim below covers the system bars too; the content keeps clear of them with its own insets.
        decorFitsSystemWindows = false,
    )

/** Tag of the scrim behind the dialog, for tests. */
internal const val SCRIM_TAG = "launch_scrim"

/** From this font scale the two actions no longer fit side by side and are stacked (launch.md, section 6). */
private const val STACK_FONT_SCALE = 1.3f
private val DialogMargin = Spacing.xxl
private val DialogMaxHeight = 560.dp
private val DialogElevation = 8.dp

/**
 * Soft update dialog. A tap outside does nothing; the system Back acts as "Later" (it calls [onLater]).
 * The dim behind it is the `scrim` token (launch.md, section 6), not the platform dim of the dialog window.
 * [snackbar] is drawn inside the dialog window, above the scrim.
 */
@Composable
fun SoftUpdateDialog(
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
    snackbar: @Composable () -> Unit = {},
) {
    Dialog(
        onDismissRequest = onLater,
        properties = SoftUpdateDialogProperties,
    ) {
        // The platform dim (black, 60 %) would stack on the token scrim, so it is turned off.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim).testTag(SCRIM_TAG)) {
            Box(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.Center,
            ) {
                SoftUpdateDialogContent(onUpdate, onLater)
                Box(Modifier.align(Alignment.BottomCenter)) { snackbar() }
            }
        }
    }
}

/** The dialog surface, separate from the window so it can be previewed and snapshot-tested. */
@Composable
fun SoftUpdateDialogContent(
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    Surface(
        modifier = modifier.padding(horizontal = DialogMargin).fillMaxWidth().heightIn(max = DialogMaxHeight),
        shape = MaterialTheme.shapes.large,
        color = AppTheme.extraColors.surfaceElevated,
        shadowElevation = DialogElevation,
    ) {
        Column(Modifier.padding(Spacing.lg)) {
            // Text scrolls; the actions stay visible at the bottom.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.launch_soft_update_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.size(Spacing.sm))
                Text(
                    text = stringResource(R.string.launch_soft_update_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(Spacing.lg))
            // Composed in the visible order, so the screen reader follows it: Later, Update; stacked: Update, Later.
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    UpdateButton(onUpdate, Modifier.fillMaxWidth())
                    LaterButton(onLater, Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LaterButton(onLater)
                    UpdateButton(onUpdate)
                }
            }
        }
    }
}

@Composable
private fun LaterButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.extraColors.textAction),
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
        modifier = modifier.heightIn(min = MinTouchTarget),
    ) {
        Text(
            stringResource(R.string.launch_later),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UpdateButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
        modifier = modifier.heightIn(min = MinTouchTarget),
    ) {
        Text(
            stringResource(R.string.launch_update),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SoftUpdatePreview() = RoomPlannerTheme { SoftUpdateDialogContent({}, {}) }
