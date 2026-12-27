package com.roomplannerar.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.collections.immutable.ImmutableMap

private const val TRACK_ALPHA = 0.3f
private const val PERCENT = 100f
private val PreviewPadding = PaddingValues(6.dp)
private val DownloadBadge = 28.dp
private val DownloadIcon = 16.dp
private val CenterBadge = 48.dp
private val RingSize = 32.dp
private val RingWidth = 3.dp
private val RetryIcon = 24.dp
private val ErrorBorder = 2.dp

/** Tests count the compositions of the cards with it. */
internal val LocalCardComposed = staticCompositionLocalOf<(String) -> Unit> { {} }

/** A card of the model grid with the states of catalog.md, section 4. The whole card is the only target. */
@Composable
internal fun ModelCard(
    model: ModelUi,
    cards: () -> ImmutableMap<String, ModelCardState>,
    asRow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read here and only here: the progress of another model does not recompose this card.
    val state by remember(model.id, cards) { derivedStateOf { cards()[model.id] } }
    val onComposed = LocalCardComposed.current
    SideEffect { onComposed(model.id) }
    val shape = MaterialTheme.shapes.medium
    val failed = state is ModelCardState.Failed
    val card =
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (failed) Modifier.border(ErrorBorder, MaterialTheme.colorScheme.error, shape) else Modifier)
            .clickable(
                role = Role.Button,
                onClickLabel = if (failed) stringResource(R.string.catalog_a11y_retry) else null,
                onClick = onClick,
            ).cardSemantics(model.name, state)
    val label = if (failed) stringResource(R.string.catalog_tap_to_retry) else null
    val picture: @Composable (Modifier) -> Unit = { frame ->
        Box(frame.aspectRatio(1f)) {
            CatalogPicture(
                url = model.previewUrl,
                contentScale = ContentScale.Fit,
                padding = PreviewPadding,
                modifier = Modifier.fillMaxSize(),
            )
            CardMark(state)
        }
    }
    Box(card) {
        if (asRow) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = RowPictureWidth).clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                picture(Modifier.width(RowPictureWidth))
                NamePlate(
                    name = model.name,
                    label = label,
                    centered = false,
                    modifier = Modifier.weight(1f).padding(Spacing.xs),
                )
            }
        } else {
            Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                picture(Modifier.fillMaxWidth())
                NamePlate(name = model.name, label = label, modifier = Modifier.padding(Spacing.xs).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Modifier.cardSemantics(
    name: String,
    state: ModelCardState?,
): Modifier {
    val description =
        when (state) {
            null, ModelCardState.Downloaded -> name
            ModelCardState.NotDownloaded -> stringResource(R.string.catalog_a11y_download_required, name)
            is ModelCardState.Downloading -> stringResource(R.string.catalog_a11y_downloading, name)
            is ModelCardState.Failed -> stringResource(R.string.catalog_a11y_failed, name)
        }
    val percent = (state as? ModelCardState.Downloading)?.percent
    val value = percent?.let { stringResource(R.string.catalog_a11y_percent, it) }
    return semantics {
        contentDescription = description
        if (state is ModelCardState.Downloading) {
            progressBarRangeInfo =
                percent?.let { ProgressBarRangeInfo(it / PERCENT, 0f..1f) } ?: ProgressBarRangeInfo.Indeterminate
        }
        if (value != null) stateDescription = value
        // Said when the download fails, without moving the focus.
        if (state is ModelCardState.Failed) liveRegion = LiveRegionMode.Polite
    }
}

/** What lies over the preview: it depends on the state only, also over the placeholder. */
@Composable
private fun BoxScope.CardMark(state: ModelCardState?) {
    when (state) {
        null, ModelCardState.Downloaded -> {
        }

        ModelCardState.NotDownloaded -> {
            RoundBadge(
                size = DownloadBadge,
                iconSize = DownloadIcon,
                iconRes = R.drawable.ic_catalog_download,
                modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.xs),
            )
        }

        is ModelCardState.Downloading -> {
            ProgressRing(state.percent, Modifier.align(Alignment.Center))
        }

        is ModelCardState.Failed -> {
            RoundBadge(
                size = CenterBadge,
                iconSize = RetryIcon,
                iconRes = R.drawable.ic_catalog_refresh,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun ProgressRing(
    percent: Int?,
    modifier: Modifier,
) {
    Box(
        modifier.size(CenterBadge).clip(CircleShape).background(
            MaterialTheme.colorScheme.scrim,
        ),
        contentAlignment = Alignment.Center,
    ) {
        val color = MaterialTheme.colorScheme.primary
        val track = AppTheme.extraColors.onImage.copy(alpha = TRACK_ALPHA)
        // The size is unknown or the file is being verified: the ring turns.
        if (percent == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(RingSize),
                color = color,
                trackColor = track,
                strokeWidth = RingWidth,
                strokeCap = StrokeCap.Butt,
            )
        } else {
            CircularProgressIndicator(
                progress = { percent / PERCENT },
                modifier = Modifier.size(RingSize),
                color = color,
                trackColor = track,
                strokeWidth = RingWidth,
                strokeCap = StrokeCap.Butt,
                gapSize = 0.dp,
            )
        }
    }
}
