package com.roomplannerar.feature.gallery

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing

private const val GRADIENT_ALPHA = 0.75f
private val PillMinHeight = 56.dp
private val TabIconSize = 24.dp

// `elevationFloating` of the design.
internal val FloatingShadow =
    Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.2f), offset = DpOffset(0.dp, 4.dp))

/** The texts and the icon that differ between the tabs. */
internal class TabTexts(
    @StringRes val label: Int,
    @StringRes val title: Int,
    @StringRes val emptyTitle: Int,
    @StringRes val emptyHint: Int,
    @StringRes val error: Int,
    @StringRes val refreshFailed: Int,
    @StringRes val noResults: Int,
    @DrawableRes val icon: Int,
)

internal val GalleryTab.texts: TabTexts
    get() =
        when (this) {
            GalleryTab.Designs -> {
                TabTexts(
                    label = R.string.gallery_tab_designs,
                    title = R.string.gallery_title_designs,
                    emptyTitle = R.string.gallery_empty_designs_title,
                    emptyHint = R.string.gallery_empty_designs_hint,
                    error = R.string.gallery_error_designs,
                    refreshFailed = R.string.gallery_refresh_failed_designs,
                    noResults = R.string.gallery_no_results_designs,
                    icon = R.drawable.ic_weekend,
                )
            }

            GalleryTab.Scans -> {
                TabTexts(
                    label = R.string.gallery_tab_scans,
                    title = R.string.gallery_title_scans,
                    emptyTitle = R.string.gallery_empty_scans_title,
                    emptyHint = R.string.gallery_empty_scans_hint,
                    error = R.string.gallery_error_scans,
                    refreshFailed = R.string.gallery_refresh_failed_scans,
                    noResults = R.string.gallery_no_results_scans,
                    icon = R.drawable.ic_view_in_ar,
                )
            }
        }

/** The floating tab pill and the "+" button over a fade of the background; touches beside the pill reach the list. */
@Composable
internal fun GalleryBottomBar(
    selected: GalleryTab,
    onSelect: (GalleryTab) -> Unit,
    @StringRes busy: Int?,
    onCreate: (GalleryItemKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = MaterialTheme.colorScheme.background
    val shape = MaterialTheme.shapes.extraLarge
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, background.copy(alpha = GRADIENT_ALPHA))))
                .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = PillMinHeight)
                    .dropShadow(shape, FloatingShadow)
                    .background(MaterialTheme.colorScheme.surfaceVariant, shape)
                    .padding(Spacing.xs)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            GalleryTab.entries.forEach { tab ->
                Tab(tab.texts, tab == selected, { onSelect(tab) }, Modifier.weight(1f))
            }
        }
        GalleryFab(busy, onCreate)
    }
}

@Composable
private fun Tab(
    texts: TabTexts,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill =
        when {
            !selected -> Color.Transparent
            dark -> MaterialTheme.colorScheme.primaryContainer
            else -> AppTheme.extraColors.surfaceElevated
        }
    val content = if (selected) AppTheme.extraColors.textAction else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier =
            modifier
                .clip(CircleShape)
                .background(fill)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .heightIn(min = MinTouchTarget)
                .padding(vertical = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs, Alignment.CenterVertically),
    ) {
        Icon(painterResource(texts.icon), contentDescription = null, Modifier.size(TabIconSize), tint = content)
        Text(
            text = stringResource(texts.label),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            textAlign = TextAlign.Center,
        )
    }
}
