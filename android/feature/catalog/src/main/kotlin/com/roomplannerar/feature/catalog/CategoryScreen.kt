package com.roomplannerar.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.TitleTopBar
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.pulse
import com.roomplannerar.core.ui.snackbar.AppSnackbarHost
import kotlinx.collections.immutable.ImmutableMap
import com.roomplannerar.core.ui.R as CoreUiR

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
    // The screen reader returns to "Filter" after the sheet.
    val filterFocus = remember { FocusRequester() }
    val content = uiState as? CategoryUiState.Content
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            var barHeight by remember { mutableStateOf(0) }
            Column(Modifier.onSizeChanged { barHeight = it.height }) {
                TitleTopBar(
                    title = content?.title ?: fallbackTitle(uiState),
                    backLabel = stringResource(R.string.catalog_back),
                    onBack = { onAction(CategoryAction.Back) },
                    status = announcement,
                    actions = {
                        if (content?.canFilter == true) FilterButton(filterFocus, onAction)
                    },
                )
                if (content != null && content.chips.isNotEmpty()) FilterChips(content.chips, onAction)
            }
            // The banner stays below the lowest of the top controls.
            PublishTopBannerInset(with(LocalDensity.current) { barHeight.toDp() })
            Box(Modifier.fillMaxSize()) {
                CategoryBody(uiState, cards, onAction, listState)
            }
        }
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    content?.sheet?.let { FilterSheet(it, onAction) }
    FocusAfterSheet(content?.sheet != null, filterFocus)
}

/** Everything under the top controls. */
@Composable
private fun CategoryBody(
    uiState: CategoryUiState,
    cards: () -> ImmutableMap<String, ModelCardState>,
    onAction: (CategoryAction) -> Unit,
    listState: LazyListState,
) {
    when (uiState) {
        CategoryUiState.Starting, CategoryUiState.Gone -> {
        }

        is CategoryUiState.Unavailable -> {
            ReplacementUnavailable(onAction)
        }

        CategoryUiState.Loading -> {
            ModelGridSkeleton()
        }

        is CategoryUiState.Offline -> {
            OfflineState(onRetry = { onAction(CategoryAction.Retry) }, stillOffline = uiState.stillOffline)
        }

        CategoryUiState.Error -> {
            ErrorState(onRetry = { onAction(CategoryAction.Retry) })
        }

        is CategoryUiState.Content -> {
            if (uiState.models.isEmpty()) {
                NoFilterResults(onAction)
            } else {
                ModelGrid(uiState, cards, onAction, listState)
            }
        }
    }
}

/** Without the grid of a category: its name when it is known, "Catalog" otherwise. */
@Composable
private fun fallbackTitle(state: CategoryUiState): String =
    when (state) {
        CategoryUiState.Starting, CategoryUiState.Gone -> {
            ""
        }

        else -> {
            (state as? CategoryUiState.Unavailable)?.title ?: stringResource(R.string.catalog_title)
        }
    }

@Composable
private fun FilterButton(
    focus: FocusRequester,
    onAction: (CategoryAction) -> Unit,
) {
    IconButton(onClick = { onAction(CategoryAction.OpenFilter) }, modifier = Modifier.screenReaderTarget(focus)) {
        Icon(
            painter = painterResource(R.drawable.ic_catalog_filter_list),
            contentDescription = stringResource(R.string.catalog_filter),
            tint = AppTheme.extraColors.textAction,
        )
    }
}

@Composable
private fun FocusAfterSheet(
    open: Boolean,
    focus: FocusRequester,
) {
    var wasOpen by remember { mutableStateOf(false) }
    if (open) SideEffect { wasOpen = true }
    ScreenReaderFocus(focus, key = open, enabled = !open && wasOpen)
}

@Composable
private fun ReplacementUnavailable(onAction: (CategoryAction) -> Unit) {
    MessageState(
        title = stringResource(R.string.catalog_replace_unavailable_title),
        message = stringResource(R.string.catalog_replace_unavailable_hint),
        iconRes = R.drawable.ic_catalog_weekend,
        actionLabel = stringResource(R.string.catalog_back),
        onAction = { onAction(CategoryAction.Back) },
    )
}

@Composable
private fun NoFilterResults(onAction: (CategoryAction) -> Unit) {
    MessageState(
        title = stringResource(R.string.catalog_filter_empty_title),
        message = stringResource(R.string.catalog_filter_empty_hint),
        iconRes = R.drawable.ic_catalog_search_off,
        secondaryActionLabel = stringResource(R.string.catalog_clear_all),
        onSecondaryAction = { onAction(CategoryAction.ClearApplied) },
        // Under the chips, not in the middle of the screen (catalog.md, 6.4).
        alignTop = true,
    )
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
                GridRow(items = row, columns = columns, spacing = Spacing.sm, itemKey = { it.id }) { model, cell ->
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

/** Placeholders of a replacement that waits for the data: one element for the screen reader. */
@Composable
private fun ModelGridSkeleton() {
    val description = stringResource(CoreUiR.string.core_ui_loading)
    val color = MaterialTheme.colorScheme.surfaceVariant
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = gridColumns(LocalDensity.current.fontScale, maxWidth)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (rememberReduceMotion()) Modifier else Modifier.pulse())
                    .clearAndSetSemantics { contentDescription = description }
                    .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            repeat(SKELETON_MODEL_ROWS) {
                GridRow(
                    items = List(columns) { it },
                    columns = columns,
                    spacing = Spacing.sm,
                    itemKey = { it },
                ) { _, cell ->
                    Column(cell.clip(MaterialTheme.shapes.medium).background(color)) {
                        if (columns == 1) {
                            Spacer(Modifier.height(RowPictureWidth))
                        } else {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f))
                            Spacer(Modifier.height(SkeletonNameHeight))
                        }
                    }
                }
            }
        }
    }
}

private const val SKELETON_MODEL_ROWS = 3
private val SkeletonNameHeight = 28.dp
