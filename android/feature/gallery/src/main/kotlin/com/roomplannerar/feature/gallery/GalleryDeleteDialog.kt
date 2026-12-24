package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.dialog.DialogAction
import com.roomplannerar.core.ui.dialog.DialogActions
import com.roomplannerar.core.ui.dialog.DialogCard
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource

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
    // No paneTitle of the same text as the title: TalkBack skips what repeats the title of a new window, and the
    // focus has to start at the heading.
    DialogCard {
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
