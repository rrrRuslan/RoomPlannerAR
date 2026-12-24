package com.roomplannerar.core.ui.dialog

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing

private val DialogElevation = 8.dp
private val DialogMaxHeight = 560.dp

/**
 * A dialog window over the `scrim` token instead of the platform dim, over the whole screen and under the system bars.
 * [onDismiss] is null when it has to stay; it is also the tap outside unless [onTapOutside] says otherwise.
 */
@Composable
fun ScrimDialog(
    onDismiss: (() -> Unit)?,
    onTapOutside: (() -> Unit)? = onDismiss,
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
        val dismiss by rememberUpdatedState(onTapOutside)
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
fun DialogCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.padding(horizontal = Spacing.xxl).fillMaxWidth().heightIn(max = DialogMaxHeight),
        shape = MaterialTheme.shapes.large,
        color = AppTheme.extraColors.surfaceElevated,
        shadowElevation = DialogElevation,
    ) {
        Column(Modifier.padding(Spacing.lg), content = content)
    }
}

/** A text button of a dialog. */
@Composable
fun DialogAction(
    @StringRes text: Int,
    color: Color,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = MinTouchTarget)) {
        Text(stringResource(text), color = color)
    }
}

/** The dismissing action, then the confirming one at the right; when they do not fit, the confirming one is on top. */
@Composable
fun DialogActions(
    dismiss: @Composable () -> Unit,
    confirm: @Composable () -> Unit,
) {
    Layout(contents = listOf(dismiss, confirm), modifier = Modifier.fillMaxWidth()) { (no, yes), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val dismissing = no.firstOrNull()?.measure(loose)
        val accept = yes.first().measure(loose)
        val gap = if (dismissing == null) 0 else Spacing.sm.roundToPx()
        val width = constraints.maxWidth
        val dismissWidth = dismissing?.width ?: 0
        if (dismissWidth + gap + accept.width <= width) {
            layout(width, maxOf(dismissing?.height ?: 0, accept.height)) {
                accept.place(width - accept.width, 0)
                dismissing?.place(width - accept.width - gap - dismissWidth, 0)
            }
        } else {
            layout(width, accept.height + (dismissing?.height ?: 0)) {
                accept.place(width - accept.width, 0)
                dismissing?.place(width - dismissWidth, accept.height)
            }
        }
    }
}
