package com.roomplannerar.feature.catalog

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.TitleTopBar
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.pulse
import kotlinx.collections.immutable.ImmutableList
import com.roomplannerar.core.ui.R as CoreUiR

private const val ROOM_FADE_MILLIS = 200
private const val UNAVAILABLE_ALPHA = 0.4f
private const val POSTER_RATIO = 21f / 20f
internal const val CATEGORY_RATIO = 5f / 4f
private val RoomWidth = 144.dp
private val LargeRoomWidth = 200.dp
private val RoomScreenMargin = 64.dp
private val SelectedBorder = 3.dp
private val SelectedMark = 24.dp
private val RoomIconSize = 20.dp
private val ClockIconSize = 16.dp
private val ClockBadge = 32.dp
private val ClockBadgeIcon = 20.dp
internal val RowPictureWidth = 96.dp

@Composable
fun CatalogScreen(
    uiState: CatalogUiState,
    onAction: (CatalogAction) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    /** The card that was left to open its category: the screen reader returns to it. */
    returnFocus: FocusRequester? = null,
    returnFocusId: String? = null,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        var barHeight by remember { mutableStateOf(0) }
        TitleTopBar(
            title = stringResource(R.string.catalog_title),
            backLabel = stringResource(R.string.catalog_back),
            onBack = { onAction(CatalogAction.Back) },
            modifier = Modifier.onSizeChanged { barHeight = it.height },
        )
        PublishTopBannerInset(with(LocalDensity.current) { barHeight.toDp() })
        Box(Modifier.fillMaxSize()) {
            when (uiState) {
                CatalogUiState.Starting -> {
                }

                CatalogUiState.Loading -> {
                    CatalogSkeleton()
                }

                is CatalogUiState.Offline -> {
                    OfflineState(onRetry = { onAction(CatalogAction.Retry) }, stillOffline = uiState.stillOffline)
                }

                CatalogUiState.Error -> {
                    ErrorState(onRetry = { onAction(CatalogAction.Retry) })
                }

                CatalogUiState.Empty -> {
                    MessageState(
                        title = stringResource(R.string.catalog_empty_title),
                        message = stringResource(R.string.catalog_empty_hint),
                        iconRes = R.drawable.ic_catalog_weekend,
                    )
                }

                is CatalogUiState.Content -> {
                    CatalogContent(uiState, onAction, listState, returnFocus, returnFocusId)
                }
            }
        }
    }
}

@Composable
private fun CatalogContent(
    state: CatalogUiState.Content,
    onAction: (CatalogAction) -> Unit,
    listState: LazyListState,
    returnFocus: FocusRequester?,
    returnFocusId: String?,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenWidth = maxWidth
        val columns = gridColumns(LocalDensity.current.fontScale, screenWidth)
        val rows = remember(state.categories, columns) { state.categories.chunked(columns) }
        val reduceMotion = rememberReduceMotion()
        if (rows.isEmpty()) {
            NoCategories { RoomStrip(state.rooms, state.selectedRoomId, screenWidth, onAction) }
            return@BoxWithConstraints
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            item(key = "rooms") { RoomStrip(state.rooms, state.selectedRoomId, screenWidth, onAction) }
            items(rows, key = { "${state.selectedRoomId}:${it.first().id}" }) { row ->
                // The categories of another room fade in.
                val fade = if (reduceMotion) null else tween<Float>(ROOM_FADE_MILLIS)
                GridRow(
                    items = row,
                    itemKey = { it.id },
                    columns = columns,
                    spacing = Spacing.lg,
                    modifier =
                        Modifier
                            .animateItem(fadeInSpec = fade, placementSpec = null, fadeOutSpec = fade)
                            .padding(horizontal = Spacing.lg),
                ) { category, cell ->
                    val focus = returnFocus?.takeIf { category.id == returnFocusId }
                    CategoryCard(
                        category = category,
                        asRow = columns == 1,
                        onClick = { onAction(CatalogAction.OpenCategory(category.id)) },
                        modifier = if (focus == null) cell else cell.screenReaderTarget(focus),
                    )
                }
            }
        }
    }
}

@Composable
private fun NoCategories(rooms: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = height)) {
            rooms()
            Box(Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.catalog_no_categories),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RoomStrip(
    rooms: ImmutableList<RoomUi>,
    selectedRoomId: String,
    screenWidth: Dp,
    onAction: (CatalogAction) -> Unit,
) {
    val density = LocalDensity.current
    val width =
        if (isLargeFont(density.fontScale)) {
            LargeRoomWidth.coerceAtMost(screenWidth - RoomScreenMargin)
        } else {
            RoomWidth
        }
    val step = with(density) { (width + Spacing.sm).roundToPx() }
    val selected = rooms.indexOfFirst { it.id == selectedRoomId }.coerceAtLeast(0)
    // Opens already scrolled to the selected room.
    val scroll = rememberScrollState(initial = selected * step)
    val reduceMotion = rememberReduceMotion()
    val cardPx = with(density) { (width + Spacing.lg * 2).roundToPx() }
    LaunchedEffect(selected, step) {
        val start = selected * step
        val visible = start >= scroll.value && start + cardPx <= scroll.value + scroll.viewportSize
        if (!visible && scroll.viewportSize > 0) {
            if (reduceMotion) scroll.scrollTo(start) else scroll.animateScrollTo(start)
        }
    }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                // Below the strip the space between the items of the list is the margin.
                .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        rooms.forEach { room ->
            RoomCard(
                room = room,
                selected = room.id == selectedRoomId,
                onClick = { onAction(CatalogAction.SelectRoom(room.id)) },
                modifier = Modifier.width(width),
            )
        }
    }
}

@Composable
private fun RoomCard(
    room: RoomUi,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description =
        if (room.available) room.name else stringResource(R.string.catalog_a11y_coming_soon, room.name)
    val shape = MaterialTheme.shapes.large
    // The whole card takes the tap, the ripple is drawn inside the poster: a clip of the card would cut the name.
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier =
            modifier
                .selectable(
                    selected = selected,
                    interactionSource = interactions,
                    indication = null,
                    enabled = room.available,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = description },
    ) {
        Column(Modifier.clearAndSetSemantics {}) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(POSTER_RATIO)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .indication(interactions, ripple())
                    .then(
                        if (selected) {
                            Modifier.border(SelectedBorder, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                CatalogPicture(
                    url = room.posterUrl,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(if (room.available) 1f else UNAVAILABLE_ALPHA),
                )
                if (selected) {
                    RoundBadge(
                        size = SelectedMark,
                        iconSize = ClockIconSize,
                        iconRes = R.drawable.ic_catalog_check,
                        color = MaterialTheme.colorScheme.primary,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.sm),
                    )
                }
                if (!room.available) ComingSoonPill(Modifier.align(Alignment.BottomCenter).padding(Spacing.sm))
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (room.iconUrl != null) {
                    CatalogIcon(
                        url = room.iconUrl,
                        size = RoomIconSize,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                }
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleSmall,
                    color =
                        if (room.available) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        }
    }
}

@Composable
private fun ComingSoonPill(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(AppTheme.extraColors.surfaceElevated)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(
            painterResource(R.drawable.ic_catalog_schedule),
            contentDescription = null,
            modifier = Modifier.size(ClockIconSize),
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.catalog_coming_soon),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CategoryCard(
    category: CategoryTileUi,
    asRow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description =
        if (category.comingSoon) {
            stringResource(R.string.catalog_a11y_coming_soon, category.name)
        } else {
            category.name
        }
    val label = if (category.comingSoon) stringResource(R.string.catalog_coming_soon) else null
    val card =
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = !category.comingSoon, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    val picture: @Composable (Modifier) -> Unit = { frame ->
        Box(frame.aspectRatio(CATEGORY_RATIO), contentAlignment = Alignment.Center) {
            CatalogPicture(
                url = category.posterUrl,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().alpha(if (category.comingSoon) UNAVAILABLE_ALPHA else 1f),
            )
            if (category.comingSoon) {
                RoundBadge(size = ClockBadge, iconSize = ClockBadgeIcon, iconRes = R.drawable.ic_catalog_schedule)
            }
        }
    }
    if (asRow) {
        Box(card) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = RowPictureWidth).clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                picture(Modifier.width(RowPictureWidth))
                NamePlate(
                    name = category.name,
                    label = label,
                    centered = false,
                    modifier = Modifier.weight(1f).padding(Spacing.xs),
                )
            }
        }
    } else {
        Box(card) {
            Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                picture(Modifier.fillMaxWidth())
                NamePlate(
                    name = category.name,
                    label = label,
                    modifier = Modifier.padding(Spacing.xs).fillMaxWidth(),
                )
            }
        }
    }
}

/** Placeholders while the first data is on the way (catalog.md, 6.1): one element for the screen reader. */
@Composable
private fun CatalogSkeleton() {
    val description = stringResource(CoreUiR.string.core_ui_loading)
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (rememberReduceMotion()) Modifier else Modifier.pulse())
                .clearAndSetSemantics { contentDescription = description }
                .padding(top = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState(), enabled = false)
                    .padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            repeat(SKELETON_ROOMS) {
                Box(Modifier.size(RoomWidth, SkeletonRoomHeight).clip(MaterialTheme.shapes.large).background(color))
            }
        }
        repeat(SKELETON_ROWS) {
            GridRow(
                items = List(SKELETON_COLUMNS) { it },
                itemKey = { it },
                columns = SKELETON_COLUMNS,
                spacing = Spacing.lg,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            ) { _, cell ->
                Column(cell.clip(MaterialTheme.shapes.medium).background(color)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(CATEGORY_RATIO))
                    Spacer(Modifier.height(SkeletonNameHeight))
                }
            }
        }
    }
}

private const val SKELETON_ROOMS = 3
private const val SKELETON_ROWS = 2
private const val SKELETON_COLUMNS = 3
private val SkeletonRoomHeight = 160.dp
private val SkeletonNameHeight = 28.dp
