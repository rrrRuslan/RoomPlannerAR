package com.roomplannerar.feature.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import kotlin.math.roundToInt

private const val TITLE_FADE_MILLIS = 150

/**
 * The fixed upper part (gallery.md, 1.1): the action bar, the large title that scrolls away under it and the line.
 * [state] holds how much of the large title is gone; without [collapsible] content the part stays expanded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GalleryTopBar(
    title: String,
    state: TopAppBarState,
    collapsible: Boolean,
    onGuide: () -> Unit,
    more: @Composable () -> Unit,
    leading: @Composable () -> Unit,
    search: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** Set in selection mode: "Done" takes the place of the buttons. */
    onDone: (() -> Unit)? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    val collapsed by remember(state, collapsible) {
        derivedStateOf { collapsible && state.heightOffsetLimit < 0 && state.heightOffset <= state.heightOffsetLimit }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = TopBarHeight).semantics { isTraversalGroup = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            // The title takes what "Cancel" and the buttons leave.
            // Read after the buttons on both sides of it.
            Box(
                Modifier.weight(1f).semantics {
                    isTraversalGroup = true
                    traversalIndex = 1f
                },
            ) { CollapsedTitle(title, collapsed, reduceMotion) }
            Row(
                modifier = Modifier.padding(end = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                if (onDone != null) {
                    DoneButton(onDone)
                } else {
                    IconButton(onClick = onGuide) {
                        Icon(
                            painter = painterResource(R.drawable.ic_help_outline),
                            contentDescription = stringResource(R.string.gallery_open_guide),
                            tint = AppTheme.extraColors.textAction,
                        )
                    }
                    more()
                }
            }
        }
        LargeTitle(title, state, collapsible, hidden = collapsed)
        search()
        Box(Modifier.fillMaxWidth().height(Spacing.sm), contentAlignment = Alignment.BottomCenter) {
            HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
        }
    }
}

@Composable
private fun CollapsedTitle(
    title: String,
    visible: Boolean,
    reduceMotion: Boolean,
) {
    val animation = if (reduceMotion) snap() else tween<Float>(TITLE_FADE_MILLIS)
    AnimatedVisibility(visible, enter = fadeIn(animation), exit = fadeOut(animation)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = Spacing.lg).semantics { heading() },
        )
    }
}

/** Moves up under the action bar, pixel for pixel with [state]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LargeTitle(
    title: String,
    state: TopAppBarState,
    collapsible: Boolean,
    hidden: Boolean,
) {
    // Scrolled away, it must not be read a second time beside the small title.
    val semantics = if (hidden) Modifier.clearAndSetSemantics {} else Modifier.semantics { heading() }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    state.heightOffsetLimit = -placeable.height.toFloat()
                    val offset = if (collapsible) state.heightOffset.roundToInt() else 0
                    val height = (placeable.height + offset).coerceAtLeast(0)
                    layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
                }.heightIn(min = MinTouchTarget),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.padding(horizontal = Spacing.lg).then(semantics),
        )
    }
}

@Composable
private fun DoneButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = MinTouchTarget),
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.textButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        contentPadding = PaddingValues(horizontal = Spacing.lg),
    ) {
        Text(
            text = stringResource(R.string.gallery_done),
            style = MaterialTheme.typography.titleMedium,
            color = AppTheme.extraColors.textAction,
        )
    }
}
