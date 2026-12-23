package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.coroutines.flow.drop

/** The text and the focus of the search field. */
@Stable
internal class GallerySearch(
    val input: TextFieldState,
) {
    var focused by mutableStateOf(false)

    /** "Cancel" stays while there is something to cancel. */
    val active: Boolean get() = focused || input.text.isNotEmpty()
}

/** [initialQuery] fills the field once; later the field is the source and reports every change. */
@Composable
internal fun rememberGallerySearch(
    initialQuery: String,
    onAction: (GalleryAction) -> Unit,
): GallerySearch {
    val field = rememberTextFieldState(initialQuery)
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { currentOnAction(GalleryAction.SetQuery(it)) }
    }
    return remember(field) { GallerySearch(field) }
}

/** "Cancel" at the left of the action bar: clears the query and hides the keyboard. */
@Composable
internal fun CancelSearch(search: GallerySearch) {
    val focus = LocalFocusManager.current
    val cancel = {
        search.input.clearText()
        focus.clearFocus()
    }
    if (!search.active) return
    TextButton(
        onClick = cancel,
        modifier = Modifier.padding(start = Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.gallery_cancel),
            style = MaterialTheme.typography.titleMedium,
            color = AppTheme.extraColors.textAction,
        )
    }
}
