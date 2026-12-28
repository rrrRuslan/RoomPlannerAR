package com.roomplannerar.feature.catalog

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import kotlin.math.ceil

private const val TWO_COLUMNS_FONT_SCALE = 1.2f
private const val LARGE_FONT_SCALE = 1.3f
private const val ONE_COLUMN_FONT_SCALE = 1.6f
private val NarrowWidth = 340.dp
private const val COLUMNS = 3

/** The text of a name plate gets smaller by these steps, in percent, to keep its words whole. */
private val PlateTextSteps = listOf(100, 95, 90, 85, 80)
private const val PERCENT = 100f

/** Columns of both grids (catalog.md, 2.3). One column means a row: the picture at the start, the texts after it. */
internal fun gridColumns(
    fontScale: Float,
    width: Dp,
): Int =
    when {
        fontScale > ONE_COLUMN_FONT_SCALE -> 1
        fontScale >= TWO_COLUMNS_FONT_SCALE || width < NarrowWidth -> 2
        else -> COLUMNS
    }

internal fun isLargeFont(fontScale: Float) = fontScale > LARGE_FONT_SCALE

/**
 * "Back", the title, the actions and the line below (catalog.md, 1.3). The title wraps and the bar grows; when one of
 * its words does not fit between the buttons, it goes to a row of its own under them: a word is never broken.
 */
@Composable
internal fun CatalogTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the screen reader says about the screen: it is read with the title and adds no stop of its own. */
    status: String? = null,
    actions: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Layout(
            contents =
                listOf(
                    {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_catalog_arrow_back),
                                contentDescription = stringResource(R.string.catalog_back),
                                tint = AppTheme.extraColors.textAction,
                            )
                        }
                    },
                    { TopBarTitle(title, status) },
                    { Row { actions() } },
                ),
            modifier = Modifier.fillMaxWidth().heightIn(min = TopBarHeight).padding(horizontal = Spacing.xs),
        ) { (backs, titles, actionRows), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val back = backs.first().measure(loose)
            val end = actionRows.first().measure(loose)
            val width = constraints.maxWidth
            val between = (width - back.width - end.width).coerceAtLeast(0)
            val below = titles.first().minIntrinsicWidth(Constraints.Infinity) > between
            val text = titles.first().measure(loose.copy(maxWidth = if (below) width else between))
            val bar = maxOf(constraints.minHeight, back.height, end.height, if (below) 0 else text.height)
            layout(width, if (below) bar + text.height else bar) {
                back.placeRelative(0, (bar - back.height) / 2)
                end.placeRelative(width - end.width, (bar - end.height) / 2)
                if (below) text.placeRelative(0, bar) else text.placeRelative(back.width, (bar - text.height) / 2)
            }
        }
        HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
    }
}

@Composable
private fun TopBarTitle(
    title: String,
    status: String?,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .padding(horizontal = Spacing.sm)
                .semantics {
                    heading()
                    if (status != null) {
                        liveRegion = LiveRegionMode.Polite
                        stateDescription = status
                    }
                },
    )
}

/**
 * Draws the texts inside smaller, by one of [PlateTextSteps], when their longest word is wider than the place, so
 * that the word is not broken (catalog.md, 2.3). Past the last step the word breaks. Lays out like a smaller font and
 * answers intrinsic measurements the same way, so the cells of a [GridRow] stay equally high.
 */
internal fun Modifier.shrinkToKeepWords(): Modifier =
    layout { measurable, constraints ->
        val longest = measurable.minIntrinsicWidth(Constraints.Infinity)
        val percent =
            if (!constraints.hasBoundedWidth) {
                PlateTextSteps.first()
            } else {
                PlateTextSteps.firstOrNull { longest * it / PERCENT <= constraints.maxWidth } ?: PlateTextSteps.last()
            }
        val scale = percent / PERCENT

        fun unscaled(size: Int) = if (size == Constraints.Infinity) size else (size / scale).toInt()
        val placeable =
            measurable.measure(
                Constraints(
                    minWidth = unscaled(constraints.minWidth),
                    maxWidth = unscaled(constraints.maxWidth),
                    minHeight = unscaled(constraints.minHeight),
                    maxHeight = unscaled(constraints.maxHeight),
                ),
            )
        layout(ceil(placeable.width * scale).toInt(), ceil(placeable.height * scale).toInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }

/** The name on a tile: on its tinted plate, never cut, and its words whole where they can be. */
@Composable
internal fun NamePlate(
    name: String,
    modifier: Modifier = Modifier,
    centered: Boolean = true,
    label: String? = null,
) {
    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.small)
                .background(AppTheme.extraColors.selectedTint)
                .padding(Spacing.xs),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        val align = if (centered) TextAlign.Center else TextAlign.Start
        Column(
            modifier = Modifier.shrinkToKeepWords(),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = align,
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = align,
                )
            }
        }
    }
}

/**
 * The name with its value at the end of the same line; the value goes to the line below when the two do not fit side
 * by side without breaking a word (catalog.md, 3).
 */
@Composable
internal fun NameAndValue(
    name: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(name, value), modifier = modifier) { (names, values), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val spacing = Spacing.sm.roundToPx()
        val width = constraints.maxWidth
        val valueWidth = values.first().maxIntrinsicWidth(Constraints.Infinity)
        val beside = width - valueWidth - spacing
        val below = names.first().minIntrinsicWidth(Constraints.Infinity) > beside
        val nameText = names.first().measure(loose.copy(maxWidth = if (below) width else beside))
        val valueText = values.first().measure(loose)
        val height = if (below) nameText.height + valueText.height else maxOf(nameText.height, valueText.height)
        layout(width, height) {
            if (below) {
                nameText.placeRelative(0, 0)
                valueText.placeRelative(0, nameText.height)
            } else {
                nameText.placeRelative(0, (height - nameText.height) / 2)
                valueText.placeRelative(width - valueText.width, (height - valueText.height) / 2)
            }
        }
    }
}

/** One row of a grid: equal widths, and every cell as high as the tallest one. */
@Composable
internal fun <T> GridRow(
    items: List<T>,
    columns: Int,
    spacing: Dp,
    /** A cell keeps what it remembers only for its own item. */
    itemKey: (T) -> Any,
    modifier: Modifier = Modifier,
    cell: @Composable (T, Modifier) -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        items.forEach { item -> key(itemKey(item)) { cell(item, Modifier.weight(1f).fillMaxHeight()) } }
        repeat(columns - items.size) { Box(Modifier.weight(1f)) }
    }
}

/** A circle with an icon on top of a picture. */
@Composable
internal fun RoundBadge(
    size: Dp,
    iconSize: Dp,
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.extraColors.surfaceElevated,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
