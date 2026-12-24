package com.roomplannerar.feature.arentry

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.dialog.DialogAction
import com.roomplannerar.core.ui.dialog.DialogActions
import com.roomplannerar.core.ui.dialog.DialogCard

private val IconSize = 96.dp

/** The dialogs of the steps before AR; [ServicesNeeded] follows a refused installation (ar-session.md, 1.3). */
enum class CameraDialog { Settings, SettingsNotOpened, BlockedByPolicy, ServicesNeeded }

/** Full screen before the system request (ar-session.md, 1.5): "Continue" is the only action; "Back" cancels. */
@Composable
fun CameraExplanationScreen(
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    PublishTopBannerInset(inset = 0.dp)
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The text scrolls; the button stays at the bottom.
        BoxWithConstraints(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_photo_camera),
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize),
                )
                Spacer(Modifier.size(Spacing.lg))
                Text(
                    text = stringResource(R.string.ar_entry_camera_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.size(Spacing.sm))
                Text(
                    text = stringResource(R.string.ar_entry_camera_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.size(Spacing.lg))
        Button(
            onClick = onContinue,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        ) {
            Text(stringResource(R.string.ar_entry_continue), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A dialog with "OK", or "Cancel" and "Open Settings" (ar-session.md, 1.3 and 1.6). */
@Composable
fun CameraDialogContent(
    dialog: CameraDialog,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    DialogCard {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                text = stringResource(dialog.title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.size(Spacing.sm))
            Text(
                text = stringResource(dialog.message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(Spacing.lg))
        val action = AppTheme.extraColors.textAction
        val settings = dialog == CameraDialog.Settings
        DialogActions(
            dismiss = { if (settings) DialogAction(R.string.ar_entry_cancel, action, onDismiss) },
            confirm = {
                if (settings) {
                    DialogAction(R.string.ar_entry_open_settings, action, onOpenSettings)
                } else {
                    DialogAction(R.string.ar_entry_ok, action, onDismiss)
                }
            },
        )
    }
}

@get:StringRes
private val CameraDialog.title: Int
    get() =
        when (this) {
            CameraDialog.Settings -> R.string.ar_entry_settings_title
            CameraDialog.SettingsNotOpened -> R.string.ar_entry_settings_failed_title
            CameraDialog.BlockedByPolicy -> R.string.ar_entry_blocked_title
            CameraDialog.ServicesNeeded -> R.string.ar_entry_services_needed_title
        }

@get:StringRes
private val CameraDialog.message: Int
    get() =
        when (this) {
            CameraDialog.Settings -> R.string.ar_entry_settings_message
            CameraDialog.SettingsNotOpened -> R.string.ar_entry_settings_failed_message
            CameraDialog.BlockedByPolicy -> R.string.ar_entry_blocked_message
            CameraDialog.ServicesNeeded -> R.string.ar_entry_services_needed_message
        }
