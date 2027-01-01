package com.roomplannerar.feature.roomscan

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.dialog.DialogAction
import com.roomplannerar.core.ui.dialog.DialogActions
import com.roomplannerar.core.ui.dialog.DialogCard
import com.roomplannerar.core.ui.dialog.ScrimDialog

private val SpinnerSize = 20.dp
private val SpinnerStroke = 2.dp

/** "Discard scan?" before an exit that loses something. */
@Composable
internal fun DiscardDialog(
    @StringRes message: Int,
    @StringRes dismiss: Int,
    onAction: (RoomScanAction) -> Unit,
) {
    ScrimDialog(onDismiss = { onAction(RoomScanAction.Back) }) {
        DialogCard {
            DialogText(R.string.room_scan_discard_title, message, Modifier.weight(1f, fill = false))
            DialogActions(
                dismiss = {
                    DialogAction(dismiss, AppTheme.extraColors.textAction) { onAction(RoomScanAction.Back) }
                },
                confirm = {
                    DialogAction(R.string.room_scan_discard, MaterialTheme.colorScheme.error) {
                        onAction(RoomScanAction.Discard)
                    }
                },
            )
        }
    }
}

/** "Name of scan" and the saving (room-scan.md, 8). */
@Composable
internal fun NameDialog(
    naming: Naming,
    onAction: (RoomScanAction) -> Unit,
) {
    ScrimDialog(
        // While it is being saved "Back" does nothing; a tap outside must not lose the name.
        onDismiss = { onAction(RoomScanAction.Back) },
        onTapOutside = null,
    ) {
        DialogCard {
            DialogText(
                title = R.string.room_scan_name_title,
                message = R.string.room_scan_name_message,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                NameField(naming, onAction)
                FieldError(naming.error?.let { stringResource(it.text()) })
            }
            DialogActions(
                dismiss = {
                    TextButton(
                        onClick = { onAction(RoomScanAction.Back) },
                        modifier = Modifier.heightIn(min = MinTouchTarget),
                        enabled = !naming.isSaving,
                    ) {
                        Text(stringResource(R.string.room_scan_cancel), color = actionColor(!naming.isSaving))
                    }
                },
                confirm = {
                    TextButton(
                        onClick = { onAction(NameAction.Save) },
                        modifier = Modifier.heightIn(min = MinTouchTarget),
                        enabled = !naming.isSaving,
                    ) {
                        if (naming.isSaving) {
                            Spinner()
                        } else {
                            Text(
                                stringResource(R.string.room_scan_save),
                                color = actionColor(),
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun actionColor(enabled: Boolean = true) =
    if (enabled) AppTheme.extraColors.textAction else AppTheme.extraColors.textTertiary

@Composable
private fun Spinner() {
    val saving = stringResource(R.string.room_scan_saving)
    CircularProgressIndicator(
        Modifier.size(SpinnerSize).semantics { contentDescription = saving },
        color = AppTheme.extraColors.textAction,
        strokeWidth = SpinnerStroke,
    )
}

@Composable
private fun DialogText(
    @StringRes title: Int,
    @StringRes message: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(title),
            Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(message),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        content()
    }
}

@Composable
private fun NameField(
    naming: Naming,
    onAction: (RoomScanAction) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // After the first layout: a node that is not placed yet cannot take the focus.
        withFrameNanos { }
        focus.requestFocus()
    }
    // The field must see its own text at once, not after the state has come back.
    var text by remember(naming.name) { mutableStateOf(naming.name) }
    val change: (String) -> Unit = {
        text = limitName(it)
        onAction(NameAction.Change(text))
    }
    val label = stringResource(R.string.room_scan_name_title)
    OutlinedTextField(
        value = text,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
        enabled = !naming.isSaving,
        textStyle = MaterialTheme.typography.bodyLarge,
        trailingIcon = {
            if (text.isNotEmpty() && !naming.isSaving) {
                IconButton(onClick = { change("") }) {
                    Icon(
                        painterResource(R.drawable.scan_clear),
                        contentDescription = stringResource(R.string.room_scan_name_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        isError = naming.error == NameError.WRONG_LENGTH,
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onAction(NameAction.Save) }),
        singleLine = true,
        shape = MaterialTheme.shapes.small,
    )
}

@StringRes
private fun NameError.text(): Int =
    when (this) {
        NameError.WRONG_LENGTH -> R.string.room_scan_name_length
        NameError.NOT_ENOUGH_STORAGE -> R.string.room_scan_not_enough_storage
        NameError.SAVE_FAILED -> R.string.room_scan_save_failed
    }
