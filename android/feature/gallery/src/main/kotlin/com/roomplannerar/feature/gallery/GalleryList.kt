package com.roomplannerar.feature.gallery

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource
import com.roomplannerar.core.ui.text.safeStringResource
import kotlinx.collections.immutable.ImmutableSet
import com.roomplannerar.core.ui.R as CoreUiR

private val SkeletonHeaderWidth = 141.dp
private val SkeletonHeaderHeight = 24.dp
private const val SKELETON_TILES = 3
private const val SKELETON_GRID_ROWS = 2
private const val NARROW_COLUMNS = 2
private const val WIDE_COLUMNS = 3
private const val LARGE_FONT_SCALE = 1.3f
private val NarrowWidth = 340.dp
private const val PULSE_HALF_MILLIS = 600

@Composable
internal fun ItemCounter(
    count: Int,
    formats: DeviceFormats,
    modifier: Modifier = Modifier,
    matched: Int? = null,
) {
    val text = counterText(count, matched, formats)
    val focus = LocalCounterFocus.current
    val focusable = if (focus == null) Modifier else Modifier.focusRequester(focus).focusable()
    // Until then the node has only its visible text and is not a live region: typing is not read out.
    val announce = matched != null && LocalCounterSettled.current
    // The margin comes before the focus: the frame of the screen reader goes around the text only.
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            modifier.padding(top = Spacing.lg).then(focusable).semantics {
                if (announce) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = text
                }
            },
    )
}

/** The plural form of the search counter follows the total: "1/1 item matched your search". */
@Composable
private fun counterText(
    count: Int,
    matched: Int?,
    formats: DeviceFormats,
): String {
    val total = formats.number(count.toLong())
    return if (matched == null) {
        safePluralStringResource(R.plurals.gallery_item_count, count, total)
    } else {
        safePluralStringResource(R.plurals.gallery_search_count, count, formats.number(matched.toLong()), total)
    }
}

/** Saved items in date groups, as a list or a grid; the group headers scroll with them. */
@Composable
internal fun GalleryList(
    content: GalleryUiState.Content,
    formats: DeviceFormats,
    state: LazyListState,
    bottomPadding: PaddingValues,
    onOpen: (() -> Unit)?,
    checkingAr: Boolean,
    modifier: Modifier = Modifier,
    asGrid: Boolean = false,
    /** Selection mode: a tap toggles the mark instead of opening. */
    selection: CardSelection? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = if (asGrid) gridColumns(maxWidth) else 1
        val gap = if (asGrid) Spacing.sm else Spacing.lg
        val tileWidth = (maxWidth - Spacing.lg * 2 - gap * (columns - 1)) / columns
        val grid = Grid(columns, with(LocalDensity.current) { tileWidth.roundToPx() }).takeIf { asGrid }
        ItemRows(content, formats, state, bottomPadding, onOpen, checkingAr, selection, columns, gap, grid)
    }
}

@Composable
private fun ItemRows(
    content: GalleryUiState.Content,
    formats: DeviceFormats,
    state: LazyListState,
    bottomPadding: PaddingValues,
    onOpen: (() -> Unit)?,
    checkingAr: Boolean,
    selection: CardSelection?,
    columns: Int,
    gap: Dp,
    grid: Grid?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = state,
        // The last card scrolls above the bottom panel.
        contentPadding =
            remember(bottomPadding) {
                BottomPadding(side = Spacing.lg) { bottomPadding.calculateBottomPadding() + Spacing.lg }
            },
    ) {
        item(key = "counter") { ItemCounter(content.itemCount, formats, matched = content.matched) }
        content.sections.forEachIndexed { index, section ->
            item(key = section.group) {
                Text(
                    text = stringResource(section.group.title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier =
                        Modifier
                            .padding(top = if (index == 0) Spacing.lg else Spacing.xxl, bottom = Spacing.lg)
                            .semantics { heading() },
                )
            }
            val top = { row: Int -> if (row == 0) 0.dp else gap }
            itemsIndexed(section.items.chunked(columns), key = { _, row -> row.first().id }) { index, row ->
                if (grid == null) {
                    val item = row.single()
                    val date = formats.dateTime(item.savedAt)
                    GalleryCard(
                        name = item.name,
                        date = date,
                        description = safeStringResource(R.string.gallery_item_description, item.name, date),
                        previewPath = item.previewPath,
                        savedAt = item.savedAt,
                        modifier = Modifier.padding(top = top(index)),
                        onClick = selection.tap(item.id, onOpen.takeUnless { checkingAr }),
                        checkingAr = checkingAr,
                        selected = selection?.let { item.id in it.ids },
                    )
                } else {
                    // Tiles of one row have the height of the tallest one.
                    Row(
                        modifier = Modifier.padding(top = top(index)).height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        row.forEach { item ->
                            val date = formats.dateTime(item.savedAt)
                            GalleryGridCard(
                                name = item.name,
                                date = date,
                                description = safeStringResource(R.string.gallery_item_description, item.name, date),
                                previewPath = item.previewPath,
                                savedAt = item.savedAt,
                                previewWidthPx = grid.tileWidthPx,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = selection.tap(item.id, onOpen.takeUnless { checkingAr }),
                                checkingAr = checkingAr,
                                selected = selection?.let { item.id in it.ids },
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

internal class CardSelection(
    val ids: ImmutableSet<String>,
    val onToggle: (String) -> Unit,
)

private fun CardSelection?.tap(
    id: String,
    open: (() -> Unit)?,
): (() -> Unit)? =
    if (this == null) {
        open
    } else {
        { onToggle(id) }
    }

/** Columns of the grid and the width of a tile. */
private class Grid(
    val columns: Int,
    val tileWidthPx: Int,
)

/** Three columns; two with a large font or on a narrow screen (gallery.md, 7.4). */
@Composable
internal fun gridColumns(width: Dp): Int =
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE || width < NarrowWidth) NARROW_COLUMNS else WIDE_COLUMNS

private val DateGroup.title: Int
    get() =
        when (this) {
            DateGroup.Previous7Days -> R.string.gallery_group_7
            DateGroup.Previous30Days -> R.string.gallery_group_30
            DateGroup.Older -> R.string.gallery_group_older
        }

/** Placeholder of the first read. It pulses unless the system animations are off. */
@Composable
internal fun GallerySkeleton(
    asGrid: Boolean = false,
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    val description = stringResource(CoreUiR.string.core_ui_loading)
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f,
        targetValue = if (reduceMotion) 1f else 0.5f,
        animationSpec = infiniteRepeatable(tween(PULSE_HALF_MILLIS), RepeatMode.Reverse),
        label = "pulse",
    )
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .clearAndSetSemantics { contentDescription = description }
                .alpha(pulse)
                .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Box(Modifier.size(SkeletonHeaderWidth, SkeletonHeaderHeight).background(color))
        if (asGrid) {
            BoxWithConstraints {
                val columns = gridColumns(maxWidth)
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    repeat(SKELETON_GRID_ROWS) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            repeat(columns) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(GridCardMinHeight)
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(color),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            repeat(SKELETON_TILES) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(CardMinHeight)
                        .clip(MaterialTheme.shapes.large)
                        .background(color),
                )
            }
        }
    }
}
