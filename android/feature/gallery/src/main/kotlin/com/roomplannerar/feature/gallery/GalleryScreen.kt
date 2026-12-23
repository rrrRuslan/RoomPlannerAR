package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.LoadingState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant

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
    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.gallery_title_designs),
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).semantics { heading() },
        )
        HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
        when (uiState) {
            GalleryUiState.Loading -> {
                LoadingState()
            }

            GalleryUiState.Empty -> {
                ItemCounter(0, formats, Modifier.padding(horizontal = Spacing.lg))
                MessageState(
                    title = stringResource(R.string.gallery_empty_title),
                    message = stringResource(R.string.gallery_empty_hint),
                )
            }

            is GalleryUiState.Content -> {
                if (uiState.refreshFailed) {
                    RefreshFailedBanner(onRetry = { onAction(GalleryAction.Retry) })
                }
                GalleryList(uiState, formats)
            }

            GalleryUiState.Error -> {
                ErrorState(onRetry = { onAction(GalleryAction.Retry) })
            }
        }
    }
}

@Composable
private fun RefreshFailedBanner(onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.gallery_refresh_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.gallery_retry))
        }
    }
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

@Preview(showBackground = true, name = "Loading")
@Composable
private fun GalleryLoadingPreview() {
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Loading, onAction = {}) }
}

@Preview(showBackground = true, name = "Empty")
@Composable
private fun GalleryEmptyPreview() {
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Empty, onAction = {}) }
}

@Preview(showBackground = true, name = "Content")
@Composable
private fun GalleryContentPreview() {
    RoomPlannerTheme { GalleryScreen(previewContent, onAction = {}) }
}

@Preview(showBackground = true, name = "Content, refresh failed")
@Composable
private fun GalleryRefreshFailedPreview() {
    RoomPlannerTheme {
        GalleryScreen(previewContent.copy(refreshFailed = true), onAction = {})
    }
}

@Preview(showBackground = true, name = "Error")
@Composable
private fun GalleryErrorPreview() {
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Error, onAction = {}) }
}
