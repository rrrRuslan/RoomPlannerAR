package com.roomplannerar.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource

private val DialogElevation = 8.dp
private val DialogMaxHeight = 560.dp

/**
 * A dialog window over the `scrim` token instead of the platform dim, over the whole screen and under the system bars.
 * [onDismiss] is null when it has to stay.
 */
@Composable
internal fun ScrimDialog(
    onDismiss: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = { onDismiss?.invoke() },
        properties =
            DialogProperties(
                dismissOnBackPress = onDismiss != null,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            // Light icons: the bars lie on the scrim in both themes.
            window?.let { WindowCompat.getInsetsController(it, view) }?.run {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        val dismiss by rememberUpdatedState(onDismiss)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // A tap outside of the content. No click semantics: the screen reader must not meet the whole screen.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim)
                    .pointerInput(Unit) { detectTapGestures { dismiss?.invoke() } },
            )
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) { content() }
        }
    }
}

/** The dialog surface, separate from the window so that it can be previewed and snapshot-tested. */
@Composable
internal fun GalleryDeleteDialogContent(
    confirmation: DeleteConfirmation,
    formats: DeviceFormats,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val count = confirmation.ids.size
    val title = safePluralStringResource(confirmation.title, count, formats.number(count.toLong()))
    val found = confirmation.scope == DeleteScope.Found
    val message = if (found) R.plurals.gallery_delete_message_found else R.plurals.gallery_delete_message
    Surface(
        modifier =
            Modifier
                .padding(horizontal = Spacing.xxl)
                .fillMaxWidth()
                // No paneTitle of the same text: TalkBack skips what repeats the title of a new window, and the focus
                // has to start at the heading.
                .heightIn(max = DialogMaxHeight),
        shape = MaterialTheme.shapes.large,
        color = AppTheme.extraColors.surfaceElevated,
        shadowElevation = DialogElevation,
    ) {
        Column(Modifier.padding(Spacing.lg)) {
            // The text scrolls; the actions stay visible.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.size(Spacing.sm))
                Text(
                    text = safePluralStringResource(message, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(Spacing.lg))
            DialogActions(
                dismiss = {
                    DialogAction(R.string.gallery_cancel, AppTheme.extraColors.textAction, onDismiss)
                },
                confirm = {
                    val all = confirmation.scope != DeleteScope.Selected
                    val text = if (all) R.string.gallery_delete_all else R.string.gallery_delete
                    DialogAction(text, MaterialTheme.colorScheme.error, onConfirm)
                },
            )
        }
    }
}

@Composable
private fun DialogAction(
    text: Int,
    color: Color,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = MinTouchTarget)) {
        Text(stringResource(text), color = color)
    }
}

/** "Cancel", then the deleting action at the right; when they do not fit, the deleting one is on top. */
@Composable
private fun DialogActions(
    dismiss: @Composable () -> Unit,
    confirm: @Composable () -> Unit,
) {
    Layout(contents = listOf(dismiss, confirm), modifier = Modifier.fillMaxWidth()) { (no, yes), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val cancel = no.first().measure(loose)
        val delete = yes.first().measure(loose)
        val gap = Spacing.sm.roundToPx()
        val width = constraints.maxWidth
        if (cancel.width + gap + delete.width <= width) {
            layout(width, maxOf(cancel.height, delete.height)) {
                delete.place(width - delete.width, 0)
                cancel.place(width - delete.width - gap - cancel.width, 0)
            }
        } else {
            layout(width, delete.height + cancel.height) {
                delete.place(width - delete.width, 0)
                cancel.place(width - cancel.width, delete.height)
            }
        }
    }
}

private val DeleteConfirmation.title: Int
    get() {
        val designs = tab == GalleryTab.Designs
        return when (scope) {
            DeleteScope.Selected -> {
                if (designs) R.plurals.gallery_delete_designs else R.plurals.gallery_delete_scans
            }

            DeleteScope.All -> {
                if (designs) R.plurals.gallery_delete_all_designs else R.plurals.gallery_delete_all_scans
            }

            DeleteScope.Found -> {
                if (designs) R.plurals.gallery_delete_found_designs else R.plurals.gallery_delete_found_scans
            }
        }
    }
