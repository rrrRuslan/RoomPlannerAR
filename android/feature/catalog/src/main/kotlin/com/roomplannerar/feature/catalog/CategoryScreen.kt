package com.roomplannerar.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.LoadingState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.snackbar.AppSnackbarHost
import kotlinx.collections.immutable.ImmutableMap

@Composable
fun CategoryScreen(
    uiState: CategoryUiState,
    /** Read by each card for itself. */
    cards: () -> ImmutableMap<String, ModelCardState>,
    onAction: (CategoryAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    /** "{count} models shown" after a change of the filter: said by the screen reader, not drawn. */
    announcement: String? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    val content = uiState as? CategoryUiState.Content
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            var barHeight by remember { mutableStateOf(0) }
            Column(Modifier.onSizeChanged { barHeight = it.height }) {
                CatalogTopBar(
                    title = content?.title.orEmpty(),
                    onBack = { onAction(CategoryAction.Back) },
                )
            }
            // The banner stays below the lowest of the top controls.
            PublishTopBannerInset(with(LocalDensity.current) { barHeight.toDp() })
            Box(Modifier.fillMaxSize()) {
                when (uiState) {
                    CategoryUiState.Starting, CategoryUiState.Gone, CategoryUiState.Unavailable -> {
                    }

                    CategoryUiState.Loading -> {
                        LoadingState()
                    }

                    is CategoryUiState.Offline -> {
                        OfflineState(onRetry = { onAction(CategoryAction.Retry) }, stillOffline = uiState.stillOffline)
                    }

                    CategoryUiState.Error -> {
                        ErrorState(onRetry = { onAction(CategoryAction.Retry) })
                    }

                    is CategoryUiState.Content -> {
                        ModelGrid(uiState, cards, onAction, listState)
                    }
                }
            }
        }
        if (announcement != null) {
            Box(
                Modifier.size(1.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                },
            )
        }
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ModelGrid(
    state: CategoryUiState.Content,
    cards: () -> ImmutableMap<String, ModelCardState>,
    onAction: (CategoryAction) -> Unit,
    listState: LazyListState,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = gridColumns(LocalDensity.current.fontScale, maxWidth)
        val rows = remember(state.models, columns) { state.models.chunked(columns) }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            items(rows, key = { it.first().id }) { row ->
                GridRow(items = row, columns = columns, spacing = Spacing.sm) { model, cell ->
                    ModelCard(
                        model = model,
                        cards = cards,
                        asRow = columns == 1,
                        onClick = { onAction(CategoryAction.SelectModel(model.id)) },
                        modifier = cell,
                    )
                }
            }
        }
    }
}
