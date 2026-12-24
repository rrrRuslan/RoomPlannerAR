package com.roomplannerar.feature.arsession

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.R as CoreUiR

private val SpinnerSize = 32.dp

/** The opaque screen while the camera and the session start; "Cancel" lies over it. */
@Composable
fun ArStartingScreen(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(Modifier.size(SpinnerSize), color = AppTheme.extraColors.textAction)
        Spacer(Modifier.size(Spacing.lg))
        Text(
            text = stringResource(R.string.ar_session_starting),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The session did not start or stopped: no camera, no system texts or codes (ar-session.md, 3.8). */
@Composable
fun ArFailureScreen(
    error: ArSessionError,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(error) {
        // After the first layout: a node that is not placed yet cannot take the focus.
        withFrameNanos { }
        focus.requestFocus()
    }
    val stopped = error == ArSessionError.RUNTIME_FAILED
    MessageState(
        title = stringResource(if (stopped) R.string.ar_session_stopped_title else R.string.ar_session_failed_title),
        message =
            stringResource(if (stopped) R.string.ar_session_stopped_message else R.string.ar_session_failed_message),
        actionLabel = stringResource(CoreUiR.string.core_ui_retry),
        onAction = onRetry,
        secondaryActionLabel = stringResource(R.string.ar_session_close),
        onSecondaryAction = onClose,
        iconRes = CoreUiR.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
        titleModifier =
            Modifier
                .focusRequester(focus)
                .focusable()
                .semantics { liveRegion = LiveRegionMode.Polite },
        modifier = modifier.background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
    )
}
