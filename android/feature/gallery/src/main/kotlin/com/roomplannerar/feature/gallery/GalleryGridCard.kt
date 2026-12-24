package com.roomplannerar.feature.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import java.time.Instant

internal val GridCardMinHeight = 211.dp
private const val PREVIEW_RATIO = 105f / 101f

/** A grid tile: the preview on top, the name and the date under it. [previewWidthPx] is the width it is decoded at. */
@Composable
internal fun GalleryGridCard(
    name: String,
    date: String,
    description: String,
    previewPath: String?,
    savedAt: Instant,
    previewWidthPx: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    checkingAr: Boolean = false,
    selected: Boolean? = null,
) {
    // Every tile is higher by the place of the mark.
    val minHeight = if (selected == null) GridCardMinHeight else GridCardMinHeight + SelectionMarkSize
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .galleryItem(description, onClick, checkingAr, MaterialTheme.colorScheme.onSurface, selected)
            .heightIn(min = minHeight),
    ) {
        Box(
            modifier =
                Modifier
                    .padding(Spacing.xxs)
                    .fillMaxWidth()
                    .aspectRatio(PREVIEW_RATIO)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val preview = rememberPreview(previewPath, savedAt, previewWidthPx)
            if (preview != null) {
                val image = preview.image
                if (image != null) {
                    Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_image),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.sm).size(PlaceholderIconSize),
                    )
                }
            }
            if (checkingAr) CheckingSpinner(Modifier.align(Alignment.TopEnd))
            if (selected == true) Box(Modifier.matchParentSize().background(AppTheme.extraColors.selectedTint))
        }
        Column(Modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = date,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected != null) {
            // At the bottom of the tile, also when another tile of the row is higher.
            Spacer(Modifier.weight(1f))
            val bottom = Modifier.align(Alignment.CenterHorizontally).padding(bottom = Spacing.sm)
            SelectionMark(selected, MaterialTheme.colorScheme.onSurface, bottom)
        }
    }
}
