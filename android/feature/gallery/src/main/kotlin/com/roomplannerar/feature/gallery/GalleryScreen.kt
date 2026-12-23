package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import com.roomplannerar.core.ui.R as CoreUiR

@Composable
fun GalleryRoute(
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The gallery header stands for the top bar: the connection banner sits below it.
    PublishTopBannerInset(inset = TopBarHeight)
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(GalleryAction.ScreenShown)
        onPauseOrDispose {}
    }
    GalleryScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    onAction: (GalleryAction) -> Unit,
    modifier: Modifier = Modifier,
    formats: DeviceFormats = rememberDeviceFormats(),
) {
    val snackbar = remember { SnackbarHostState() }
    RefreshFailedMessage((uiState as? GalleryUiState.Loaded)?.refreshFailure, snackbar, onAction)
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.gallery_title_designs),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).semantics { heading() },
            )
            HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
            when (uiState) {
                GalleryUiState.Loading -> GallerySkeleton()
                is GalleryUiState.Empty -> EmptyDesigns(formats)
                is GalleryUiState.Content -> GalleryList(uiState, formats)
                GalleryUiState.Error -> StorageError(onRetry = { onAction(GalleryAction.Retry) })
            }
        }
        GallerySnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** Stays until "Retry", a swipe, or a successful read. */
@Composable
private fun RefreshFailedMessage(
    failure: Int?,
    snackbar: SnackbarHostState,
    onAction: (GalleryAction) -> Unit,
) {
    val message = stringResource(R.string.gallery_refresh_failed_designs)
    val retry = stringResource(R.string.gallery_retry)
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(failure) {
        if (failure != null) currentOnAction(snackbar.showRetry(message, retry))
    }
}

@Composable
private fun EmptyDesigns(formats: DeviceFormats) {
    Column {
        ItemCounter(0, formats, Modifier.padding(horizontal = Spacing.lg))
        MessageState(
            title = stringResource(R.string.gallery_empty_designs_title),
            message = stringResource(R.string.gallery_empty_designs_hint),
            iconRes = R.drawable.ic_weekend,
        )
    }
}

@Composable
private fun StorageError(onRetry: () -> Unit) {
    MessageState(
        title = stringResource(R.string.gallery_error_title),
        message = stringResource(R.string.gallery_error_designs),
        actionLabel = stringResource(R.string.gallery_retry),
        onAction = onRetry,
        iconRes = CoreUiR.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
    )
}

private val previewContent =
    GalleryUiState.Content(
        sections =
            persistentListOf(
                GallerySectionUi(
                    DateGroup.Previous7Days,
                    persistentListOf(GalleryItemUi("1", "Living room", Instant.parse("2026-12-12T15:05:00Z"))),
                ),
            ),
        itemCount = 1,
    )

@Composable
private fun PreviewScreen(uiState: GalleryUiState) {
    RoomPlannerTheme { GalleryScreen(uiState, onAction = {}) }
}

@Preview(showBackground = true, name = "Loading")
@Composable
private fun GalleryLoadingPreview() = PreviewScreen(GalleryUiState.Loading)

@Preview(showBackground = true, name = "Empty")
@Composable
private fun GalleryEmptyPreview() = PreviewScreen(GalleryUiState.Empty())

@Preview(showBackground = true, name = "Content")
@Composable
private fun GalleryContentPreview() = PreviewScreen(previewContent)

@Preview(showBackground = true, name = "Content, refresh failed")
@Composable
private fun GalleryRefreshFailedPreview() = PreviewScreen(previewContent.copy(refreshFailure = 1))

@Preview(showBackground = true, name = "Error")
@Composable
private fun GalleryErrorPreview() = PreviewScreen(GalleryUiState.Error)
