package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.LoadingState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource
import com.roomplannerar.core.ui.text.safeStringResource
import kotlinx.collections.immutable.persistentListOf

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
) {
    Column(modifier = modifier.fillMaxSize()) {
        GalleryHeader(itemCount = uiState.itemCount)
        when (uiState) {
            GalleryUiState.Loading -> {
                LoadingState()
            }

            GalleryUiState.Empty -> {
                MessageState(
                    title = stringResource(R.string.gallery_empty_title),
                    message = stringResource(R.string.gallery_empty_hint),
                )
            }

            is GalleryUiState.Content -> {
                if (uiState.refreshFailed) {
                    RefreshFailedBanner(onRetry = { onAction(GalleryAction.Retry) })
                }
                GalleryList(uiState.items)
            }

            GalleryUiState.Error -> {
                ErrorState(onRetry = { onAction(GalleryAction.Retry) })
            }
        }
    }
}

private val GalleryUiState.itemCount: Int?
    get() =
        when (this) {
            GalleryUiState.Empty -> 0
            is GalleryUiState.Content -> items.size
            GalleryUiState.Loading, GalleryUiState.Error -> null
        }

@Composable
private fun GalleryHeader(itemCount: Int?) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = stringResource(R.string.gallery_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (itemCount != null) {
            val count = rememberDeviceFormats().number(itemCount.toLong())
            Text(
                text = safePluralStringResource(R.plurals.gallery_item_count, itemCount, count),
                style = MaterialTheme.typography.bodyMedium,
            )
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

@Composable
private fun GalleryList(items: List<GalleryItemUi>) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(items, key = { it.id }) { item ->
            val description = safeStringResource(R.string.gallery_item_description, item.name)
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp)
                        .semantics { contentDescription = description },
            )
        }
    }
}

private val previewItems =
    persistentListOf(
        GalleryItemUi("1", "Living room"),
        GalleryItemUi("2", "Bedroom"),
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
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Content(previewItems), onAction = {}) }
}

@Preview(showBackground = true, name = "Content, refresh failed")
@Composable
private fun GalleryRefreshFailedPreview() {
    RoomPlannerTheme {
        GalleryScreen(GalleryUiState.Content(previewItems, refreshFailed = true), onAction = {})
    }
}

@Preview(showBackground = true, name = "Error")
@Composable
private fun GalleryErrorPreview() {
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Error, onAction = {}) }
}
