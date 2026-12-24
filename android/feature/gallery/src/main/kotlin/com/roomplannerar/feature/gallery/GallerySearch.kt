package com.roomplannerar.feature.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.coroutines.delay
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

/**
 * [initialQuery] fills the field once; later the field is the source and reports every change.
 * [onNewQuery] follows a change to a non-empty query, not the query the screen came back with.
 */
@Composable
internal fun rememberGallerySearch(
    initialQuery: String,
    onAction: (GalleryAction) -> Unit,
    onNewQuery: () -> Unit,
): GallerySearch {
    val field = rememberTextFieldState(initialQuery)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnNewQuery by rememberUpdatedState(onNewQuery)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect {
            currentOnAction(GalleryAction.SetQuery(it))
            if (it.isNotEmpty()) currentOnNewQuery()
        }
    }
    return remember(field) { GallerySearch(field) }
}

/** "Cancel" at the left of the action bar: clears the query and hides the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CancelSearch(search: GallerySearch) {
    val focus = LocalFocusManager.current
    val cancel = {
        search.input.clearText()
        focus.clearFocus()
    }
    // The first "Back" only hides the keyboard. This handler is registered after the keyboard's one and
    // would be called first, so it is off while the keyboard is shown.
    BackHandler(enabled = search.input.text.isNotEmpty() && !WindowInsets.isImeVisible, onBack = cancel)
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

/** A drag of the list hides the keyboard; the query stays. */
@Composable
internal fun HideKeyboardOnDrag(list: LazyListState) {
    val focus = LocalFocusManager.current
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) focus.clearFocus() }
    }
}

/** How much of the screen the keyboard takes above the navigation bar. */
@Composable
internal fun keyboardHeight(): Dp =
    with(LocalDensity.current) {
        (WindowInsets.ime.getBottom(this) - WindowInsets.navigationBars.getBottom(this)).coerceAtLeast(0).toDp()
    }

/** The number of matches read out by the screen reader: it follows the typing after a pause. */
internal val LocalSpokenMatches = compositionLocalOf<Int?> { null }

@Composable
internal fun rememberSpokenMatches(matched: Int?): Int? {
    var spoken by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(matched) {
        delay(ANNOUNCE_AFTER_MILLIS)
        spoken = matched
    }
    return spoken
}

private const val ANNOUNCE_AFTER_MILLIS = 500L
