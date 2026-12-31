package com.roomplannerar.feature.consent

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.onetime.OneTimeButton
import com.roomplannerar.core.ui.onetime.OneTimeScreen
import com.roomplannerar.core.ui.onetime.OneTimeTitle
import com.roomplannerar.core.ui.onetime.ProductLogo
import com.roomplannerar.core.ui.text.shrinkToKeepWords

private val LogoSize = 72.dp

/** `onboarding-and-consent.md`, section 3. */
@Composable
fun ConsentScreen(
    uiState: ConsentUiState,
    onAction: (ConsentAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.consent_title)
    OneTimeScreen(
        paneTitle = title,
        modifier = modifier,
        // The two answers look the same: neither is the expected one.
        actions = {
            OneTimeButton(stringResource(R.string.consent_allow), { onAction(ConsentAction.Allow) }, primary = false)
            OneTimeButton(stringResource(R.string.consent_deny), { onAction(ConsentAction.Deny) }, primary = false)
        },
    ) {
        ProductLogo(LogoSize)
        Spacer(Modifier.height(Spacing.xl))
        OneTimeTitle(title, MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(Spacing.lg))
        Paragraph(stringResource(R.string.consent_collected))
        Spacer(Modifier.height(Spacing.md))
        Paragraph(stringResource(R.string.consent_not_collected))
        Spacer(Modifier.height(Spacing.md))
        Paragraph(stringResource(R.string.consent_change_later))
    }
    // A dialog is a window of its own and would stay above the forced update screen, which keeps the lifecycle of
    // what it covers below STARTED.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (uiState.saveFailed && lifecycle.isAtLeast(Lifecycle.State.STARTED)) {
        SaveFailedDialog { onAction(ConsentAction.ContinueAfterFailure) }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.shrinkToKeepWords(),
    )
}

/** A tap outside does nothing; "Back" goes on, like the button. */
@Composable
private fun SaveFailedDialog(onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onContinue,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.consent_save_failed_title)) },
        text = { Text(stringResource(R.string.consent_save_failed_message)) },
        confirmButton = {
            TextButton(onClick = onContinue) {
                Text(stringResource(R.string.consent_save_failed_action), color = AppTheme.extraColors.textAction)
            }
        },
    )
}

@Preview
@Composable
private fun ConsentPreview() = RoomPlannerTheme { ConsentScreen(ConsentUiState(), {}) }

@Preview
@Composable
private fun ConsentSaveFailedPreview() = RoomPlannerTheme { ConsentScreen(ConsentUiState(saveFailed = true), {}) }
