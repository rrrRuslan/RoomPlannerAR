package com.roomplannerar.feature.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import java.time.Instant
import kotlin.math.max

internal val CardMinHeight = 153.dp
private val ScrimFadeHeight = 48.dp
internal val PlaceholderIconSize = 48.dp
private val SpinnerBackSize = 40.dp
private val SpinnerSize = 24.dp

/**
 * A list card: the preview fills it, the name and the date lie on a shade at the bottom.
 * [description] is the whole card for the screen reader, with the full name even when the card cuts it.
 */
@Composable
internal fun GalleryCard(
    name: String,
    date: String,
    description: String,
    previewPath: String?,
    savedAt: Instant,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    checkingAr: Boolean = false,
    /** Null outside of selection mode. */
    selected: Boolean? = null,
) {
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .galleryItem(description, onClick, checkingAr, AppTheme.extraColors.onImage, selected),
    ) {
        val preview = rememberPreview(previewPath, savedAt, constraints.maxWidth)
        preview?.image?.let {
            Image(it, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        if (selected == true) Box(Modifier.matchParentSize().background(AppTheme.extraColors.selectedTint))
        CardBody(name, date, placeholder = preview != null && preview.image == null, selecting = selected != null)
        if (selected != null) {
            val corner = Modifier.align(Alignment.BottomEnd).padding(Spacing.lg)
            SelectionMark(selected, AppTheme.extraColors.onImage, corner)
        }
        if (checkingAr) CheckingSpinner(Modifier.align(Alignment.TopEnd))
    }
}

/** A card of the list or the grid as one node for touch and the screen reader. */
@Composable
internal fun Modifier.galleryItem(
    description: String,
    onClick: (() -> Unit)?,
    checkingAr: Boolean,
    pressColor: Color,
    selected: Boolean? = null,
): Modifier {
    val checking = stringResource(R.string.gallery_checking_ar)
    val selection =
        selected?.let {
            stringResource(
                if (it) R.string.gallery_selected else R.string.gallery_not_selected,
            )
        }
    return clickable(enabled = onClick != null, interactionSource = null, indication = ripple(color = pressColor)) {
        onClick?.invoke()
    }.clearAndSetSemantics {
        contentDescription = description
        role = if (selected == null) Role.Button else Role.Checkbox
        if (selected != null) toggleableState = ToggleableState(selected)
        if (onClick == null) disabled()
        (selection ?: checking.takeIf { checkingAr })?.let { stateDescription = it }
        onClick?.let { open ->
            onClick {
                open()
                true
            }
        }
    }
}

/** Top right corner of the preview: the design cannot be opened until AR support is known. */
@Composable
internal fun CheckingSpinner(modifier: Modifier) {
    Box(
        modifier =
            modifier
                .padding(Spacing.sm)
                .size(SpinnerBackSize)
                .background(MaterialTheme.colorScheme.scrim, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(SpinnerSize),
            color = AppTheme.extraColors.onImage,
            strokeWidth = Spacing.xxs,
        )
    }
}

/** [image] is null when there is no picture to show. */
internal class Preview(
    val image: ImageBitmap?,
)

/** Null while the file is being read. */
@Composable
internal fun rememberPreview(
    path: String?,
    savedAt: Instant,
    widthPx: Int,
): Preview? {
    val loader = LocalPreviewLoader.current
    // New keys start a new state: the picture of another file must not stay on the card.
    var preview by
        remember(path, savedAt, widthPx, loader) {
            mutableStateOf(if (path == null) Preview(null) else loader.cached(path, widthPx)?.let(::Preview))
        }
    LaunchedEffect(path, savedAt, widthPx, loader) {
        preview = Preview(path?.let { loader.load(it, widthPx) })
    }
    return preview
}

/**
 * The text block at the bottom and the free part of the card above it, where the placeholder icon is centred.
 * The free part is at least as high as the fade, so the icon never gets under the text.
 */
@Composable
private fun CardBody(
    name: String,
    date: String,
    placeholder: Boolean,
    selecting: Boolean,
) {
    Layout(
        contents = listOf({ FreePart(placeholder) }, { CardText(name, date, selecting) }),
        modifier = Modifier.fillMaxWidth().heightIn(min = CardMinHeight),
    ) { (free, text), constraints ->
        val textBlock = text.first().measure(constraints.copy(minHeight = 0))
        val height = max(constraints.minHeight, textBlock.height + ScrimFadeHeight.roundToPx())
        val freeHeight = height - textBlock.height
        val freePart = free.first().measure(Constraints.fixed(textBlock.width, freeHeight))
        layout(textBlock.width, height) {
            freePart.place(0, 0)
            textBlock.place(0, freeHeight)
        }
    }
}

@Composable
private fun FreePart(placeholder: Boolean) {
    Box(contentAlignment = Alignment.Center) {
        Spacer(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(ScrimFadeHeight)
                .background(Brush.verticalGradient(listOf(Color.Transparent, AppTheme.extraColors.imageScrim))),
        )
        if (placeholder) {
            Icon(
                painter = painterResource(R.drawable.ic_image),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // At least this much stays between the icon and the edges of the free part: it shrinks if needed.
                modifier = Modifier.padding(vertical = Spacing.sm).size(PlaceholderIconSize),
            )
        }
    }
}

@Composable
private fun CardText(
    name: String,
    date: String,
    selecting: Boolean,
) {
    val colors = AppTheme.extraColors
    // The mark has its own place at the right of the text.
    val end = if (selecting) Spacing.lg + MinTouchTarget else Spacing.lg
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.imageScrim)
            .padding(start = Spacing.lg, top = Spacing.lg, end = end, bottom = Spacing.lg),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onImage,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(text = date, style = MaterialTheme.typography.bodySmall, color = colors.onImageSecondary)
    }
}
