package com.roomplannerar.feature.arsession.editor

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.feature.arsession.R

/** "Discard Changes"; a tap outside and the system "Back" close it without an action. */
@Composable
fun DiscardDialog(onAction: (ArEditorAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(ArEditorAction.DismissDialog) },
        title = { Text(stringResource(R.string.ar_editor_discard_title)) },
        text = {
            Text(
                stringResource(R.string.ar_editor_discard_message),
                Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(ArEditorAction.Discard) },
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text(stringResource(R.string.ar_editor_discard), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onAction(ArEditorAction.DismissDialog) },
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text(stringResource(R.string.ar_editor_cancel), color = AppTheme.extraColors.textAction)
            }
        },
        containerColor = AppTheme.extraColors.surfaceElevated,
    )
}
