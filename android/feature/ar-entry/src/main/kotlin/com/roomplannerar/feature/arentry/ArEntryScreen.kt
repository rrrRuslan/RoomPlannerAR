package com.roomplannerar.feature.arentry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.dialog.DialogCard
import com.roomplannerar.core.ui.dialog.ScrimDialog
import com.roomplannerar.core.ui.R as CoreUiR

/** A full screen over the main one: touches do not go through. */
private val ConsumeTouches =
    Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/** What lies over the main screen while AR cannot start yet. */
@Composable
fun ArEntryScreen(
    uiState: ArEntryUiState,
    onAction: (ArEntryAction) -> Unit,
) {
    val cancel = { onAction(ArEntryAction.Cancel) }
    when (uiState) {
        ArEntryUiState.Idle, ArEntryUiState.Opening -> {}

        ArEntryUiState.Busy -> {
            BackHandler(onBack = cancel)
        }

        is ArEntryUiState.Installing -> {
            uiState.retried?.let {
                ArBlockedScreen(ArEntryUiState.Blocked(it, retrying = true), onRetry = {}, onClose = cancel)
            }
        }

        ArEntryUiState.ServicesDeclined -> {
            ScrimDialog(onDismiss = cancel) {
                CameraDialogContent(CameraDialog.ServicesNeeded, cancel, onOpenSettings = {})
            }
        }

        is ArEntryUiState.Blocked -> {
            ArBlockedScreen(uiState, onRetry = { onAction(ArEntryAction.Retry) }, onClose = cancel)
        }

        ArEntryUiState.CameraExplanation -> {
            CameraExplanationScreen(
                onContinue = { onAction(ArEntryAction.Continue) },
                onBack = cancel,
                modifier = ConsumeTouches,
            )
        }

        is ArEntryUiState.Camera -> {
            ScrimDialog(onDismiss = cancel) {
                CameraDialogContent(uiState.dialog, cancel) { onAction(ArEntryAction.OpenSettings) }
            }
        }

        ArEntryUiState.LowerAccuracyWarning -> {
            // Only "Back" and "Got it" close it.
            ScrimDialog(onDismiss = cancel, onTapOutside = null) {
                LowerAccuracyWarning { onAction(ArEntryAction.GotIt) }
            }
        }
    }
}

@Composable
fun ArBlockedScreen(
    state: ArEntryUiState.Blocked,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    PublishTopBannerInset(inset = TopBarHeight)
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.reason) {
        // After the first layout: a node that is not placed yet cannot take the focus.
        withFrameNanos { }
        focus.requestFocus()
    }
    val unsupported = state.reason == ArBlock.Unsupported
    val failed = state.reason == ArBlock.CheckFailed || state.reason == ArBlock.ServicesFailed
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(ConsumeTouches)) {
        Box(Modifier.heightIn(min = TopBarHeight).padding(horizontal = Spacing.xs), Alignment.CenterStart) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.ar_entry_close))
            }
        }
        MessageState(
            title = stringResource(state.reason.title),
            message = stringResource(state.reason.message),
            actionLabel = stringResource(if (unsupported) R.string.ar_entry_ok else CoreUiR.string.core_ui_retry),
            onAction = if (unsupported) onClose else onRetry,
            actionLoading = state.retrying,
            iconRes =
                when {
                    unsupported -> R.drawable.ic_block
                    failed -> CoreUiR.drawable.ic_warning
                    else -> CoreUiR.drawable.ic_wifi_off
                },
            iconTint =
                if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            titleModifier = Modifier.focusRequester(focus).focusable(),
        )
    }
}

private val ArBlock.title: Int
    get() =
        when (this) {
            ArBlock.Offline, ArBlock.ServicesOffline -> CoreUiR.string.core_ui_offline_title
            ArBlock.CheckFailed, ArBlock.ServicesFailed -> CoreUiR.string.core_ui_error_title
            ArBlock.Unsupported -> R.string.ar_entry_unsupported_title
        }

private val ArBlock.message: Int
    get() =
        when (this) {
            ArBlock.Offline -> R.string.ar_entry_offline_message
            ArBlock.ServicesOffline -> R.string.ar_entry_services_offline_message
            ArBlock.CheckFailed -> R.string.ar_entry_check_failed_message
            ArBlock.ServicesFailed -> R.string.ar_entry_services_failed_message
            ArBlock.Unsupported -> R.string.ar_entry_unsupported_message
        }

/** ar-session.md, 1.4. */
@Composable
fun LowerAccuracyWarning(onGotIt: () -> Unit) {
    DialogCard {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.ar_entry_accuracy_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.size(Spacing.sm))
            Text(
                text = stringResource(R.string.ar_entry_accuracy_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.size(Spacing.lg))
        Button(
            onClick = onGotIt,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        ) {
            Text(stringResource(R.string.ar_entry_got_it), style = MaterialTheme.typography.titleMedium)
        }
    }
}
