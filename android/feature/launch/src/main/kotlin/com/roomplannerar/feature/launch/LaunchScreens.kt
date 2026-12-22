package com.roomplannerar.feature.launch

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.R as UiR

private val SpinnerSize = 32.dp

/** Loading screen: a 32dp spinner, no text, no buttons, and the connection banner does not move it. */
@Composable
fun LaunchLoadingScreen(modifier: Modifier = Modifier) {
    val description = stringResource(UiR.string.core_ui_loading)
    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(SpinnerSize).semantics { contentDescription = description },
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Layout of the error, offline and forced update screens: content below the safe area and, while a connection
 * banner is visible, below the banner + 8dp (launch.md, "Розкладка LaunchState").
 */
@Composable
private fun LaunchStateLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bannerBottom = LocalTopBannerInset.current?.bannerBottom ?: 0.dp
    val target: Dp = if (bannerBottom > 0.dp) maxOf(safeTop, bannerBottom + Spacing.sm) else safeTop
    val top by animateDpAsState(
        target,
        animationSpec = if (rememberReduceMotion()) snap() else tween(BANNER_SHIFT_MILLIS),
        label = "launch-top",
    )
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ).padding(top = top),
    ) { content() }
}

private const val BANNER_SHIFT_MILLIS = 200

@Composable
fun LaunchErrorScreen(
    onRetry: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchStateLayout(modifier) {
        MessageState(
            title = stringResource(UiR.string.core_ui_error_title),
            message = stringResource(R.string.launch_error_message),
            actionLabel = stringResource(UiR.string.core_ui_retry),
            onAction = onRetry,
            secondaryActionLabel = stringResource(R.string.launch_continue),
            onSecondaryAction = onContinue,
            iconRes = UiR.drawable.ic_warning,
            iconTint = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
fun LaunchOfflineScreen(
    onRetry: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    retrying: Boolean = false,
) {
    LaunchStateLayout(modifier) {
        MessageState(
            title = stringResource(UiR.string.core_ui_offline_title),
            message = stringResource(R.string.launch_offline_message),
            actionLabel = stringResource(UiR.string.core_ui_retry),
            onAction = onRetry,
            secondaryActionLabel = stringResource(R.string.launch_continue),
            onSecondaryAction = onContinue,
            iconRes = UiR.drawable.ic_wifi_off,
            actionLoading = retrying,
        )
    }
}

/** Blocking screen: one action, no way to close it. */
@Composable
fun ForcedUpdateScreen(
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pane = stringResource(R.string.launch_update_required_title)
    LaunchStateLayout(modifier.semantics { paneTitle = pane }) {
        MessageState(
            title = pane,
            message = stringResource(R.string.launch_update_required_message),
            actionLabel = stringResource(R.string.launch_update),
            onAction = onUpdate,
            iconRes = R.drawable.ic_update,
            iconTint = AppTheme.extraColors.textAccent,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LoadingPreview() = RoomPlannerTheme { LaunchLoadingScreen() }

@Preview(showBackground = true)
@Composable
private fun ErrorPreview() = RoomPlannerTheme { LaunchErrorScreen({}, {}) }

@Preview(showBackground = true)
@Composable
private fun OfflinePreview() = RoomPlannerTheme { LaunchOfflineScreen({}, {}) }

@Preview(showBackground = true)
@Composable
private fun OfflineRetryingPreview() = RoomPlannerTheme { LaunchOfflineScreen({}, {}, retrying = true) }

@Preview(showBackground = true)
@Composable
private fun ForcedUpdatePreview() = RoomPlannerTheme { ForcedUpdateScreen({}) }
