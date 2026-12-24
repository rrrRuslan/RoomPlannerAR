package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ui.dialog.ScrimDialog
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource

private val ProgressSize = 32.dp

/** Everything the deletion puts over the gallery: the dialog, the spinner and the failure message. */
@Composable
internal fun GalleryDeletionHost(
    deletion: DeletionState,
    formats: DeviceFormats,
    snackbar: SnackbarHostState,
    onAction: (GalleryAction) -> Unit,
) {
    deletion.confirmation?.let { confirmation ->
        val dismiss = { onAction(DeletionAction.Dismiss) }
        ScrimDialog(onDismiss = dismiss) {
            GalleryDeleteDialogContent(confirmation, formats, dismiss) { onAction(DeletionAction.Confirm) }
        }
    }
    if (deletion.blocking) {
        // Neither touches nor "Back" get through: nothing can be deleted twice.
        ScrimDialog(onDismiss = null) { GalleryProgress() }
    }
    deletion.failure?.let { FailureMessage(it, formats, snackbar, onAction) }
}

@Composable
internal fun GalleryProgress() {
    val loading = stringResource(R.string.gallery_deleting)
    CircularProgressIndicator(
        modifier = Modifier.size(ProgressSize).semantics { contentDescription = loading },
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun FailureMessage(
    failure: DeleteFailure,
    formats: DeviceFormats,
    snackbar: SnackbarHostState,
    onAction: (GalleryAction) -> Unit,
) {
    val plural =
        if (failure.tab == GalleryTab.Designs) {
            R.plurals.gallery_delete_failed_designs
        } else {
            R.plurals.gallery_delete_failed_scans
        }
    val message = safePluralStringResource(plural, failure.count, formats.number(failure.count.toLong()))
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(failure.number) {
        snackbar.showSnackbar(message)
        currentOnAction(DeletionAction.FailureShown)
    }
}
