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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight

private const val TWO_COLUMNS_FONT_SCALE = 1.3f
private const val ONE_COLUMN_FONT_SCALE = 1.6f
private val NarrowWidth = 340.dp
private const val COLUMNS = 3

/** Columns of both grids (catalog.md, 2.3). One column means a row: the picture at the start, the texts after it. */
internal fun gridColumns(
    fontScale: Float,
    width: Dp,
): Int =
    when {
        fontScale > ONE_COLUMN_FONT_SCALE -> 1
        fontScale > TWO_COLUMNS_FONT_SCALE || width < NarrowWidth -> 2
        else -> COLUMNS
    }

internal fun isLargeFont(fontScale: Float) = fontScale > TWO_COLUMNS_FONT_SCALE

/** "Back", the title (it wraps, the bar grows), the actions and the line below (catalog.md, 1.3). */
@Composable
internal fun CatalogTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = TopBarHeight).padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_catalog_arrow_back),
                    contentDescription = stringResource(R.string.catalog_back),
                    tint = AppTheme.extraColors.textAction,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics { heading() },
            )
            actions()
        }
        HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
    }
}

/** The name on a tile: on its tinted plate, never cut. */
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

/** One row of a grid: equal widths, and every cell as high as the tallest one. */
@Composable
internal fun <T> GridRow(
    items: List<T>,
    columns: Int,
    spacing: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable (T, Modifier) -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        items.forEach { item -> cell(item, Modifier.weight(1f).fillMaxHeight()) }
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
