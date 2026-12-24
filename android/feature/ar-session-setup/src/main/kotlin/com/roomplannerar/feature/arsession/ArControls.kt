package com.roomplannerar.feature.arsession

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing

private val CircleSize = 68.dp
private val LargeCircleSize = 112.dp
private val InnerInset = 6.dp
private val ArcWidth = 4.dp
private val PillWidth = 80.dp
private val PillHeight = 48.dp
private val RefreshIcon = 24.dp
private const val PERCENT = 100
private const val FULL_CIRCLE = 360f
private const val TOP = -90f
private const val MILESTONE = 25

/** Above this font scale the middle button takes its own row. */
const val LARGE_FONT = 1.3f

/**
 * "Cancel" (or the temporary "Close"), the middle button and "Skip". The sides have the same width, so the middle
 * stays in the middle; the screen reader goes left, middle, right at any font size.
 */
@Composable
fun ArControls(
    leftAction: ArSessionAction,
    center: ArCenter?,
    skip: Boolean?,
    onAction: (ArSessionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val large = LocalDensity.current.fontScale > LARGE_FONT
    val left: @Composable (Modifier) -> Unit = { place ->
        val label = if (leftAction == ArSessionAction.Close) R.string.ar_session_close else R.string.ar_session_cancel
        Pill(stringResource(label), enabled = true, place.order(1f)) { onAction(leftAction) }
    }
    val right: @Composable (Modifier) -> Unit = { place ->
        if (skip == null) {
            Spacer(place)
        } else {
            val tap = { onAction(ArSessionAction.Skip) }
            Pill(stringResource(R.string.ar_session_skip), skip, place.order(3f), tap)
        }
    }
    val middle: @Composable () -> Unit = {
        if (center != null) CenterButton(center, large, onAction, Modifier.order(2f))
    }
    val group = modifier.fillMaxWidth().semantics { isTraversalGroup = true }
    if (large) {
        Column(group, Arrangement.spacedBy(Spacing.md), Alignment.CenterHorizontally) {
            middle()
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                left(Modifier.weight(1f))
                right(Modifier.weight(1f))
            }
        }
    } else {
        Row(group, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), Alignment.CenterStart) { left(Modifier.defaultMinSize(minWidth = PillWidth)) }
            middle()
            Box(Modifier.weight(1f), Alignment.CenterEnd) { right(Modifier.defaultMinSize(minWidth = PillWidth)) }
        }
    }
}

private fun Modifier.order(index: Float) = semantics { traversalIndex = index }

@Composable
private fun Pill(
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = cameraOverlay,
        contentColor =
            if (enabled) MaterialTheme.colorScheme.onSurface else AppTheme.extraColors.textTertiary,
        modifier = modifier.defaultMinSize(minHeight = PillHeight).semantics { role = Role.Button },
    ) {
        Box(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CenterButton(
    center: ArCenter,
    large: Boolean,
    onAction: (ArSessionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The circle grows with its text, up to 112dp.
    val size =
        if (large) (CircleSize * LocalDensity.current.fontScale).coerceAtMost(LargeCircleSize) else CircleSize
    val place = modifier.size(size)
    when (center) {
        is ArCenter.Progress -> {
            Progress(center.percent, place)
        }

        is ArCenter.Scan -> {
            Circle(center.enabled, { onAction(ArSessionAction.Scan) }, place) {
                Label(stringResource(R.string.ar_session_scan))
            }
        }

        ArCenter.Ok -> {
            Circle(true, { onAction(ArSessionAction.Ok) }, place) { Label(stringResource(R.string.ar_session_ok)) }
        }

        ArCenter.Restart -> {
            val name = stringResource(R.string.ar_session_restart)
            Circle(true, { onAction(ArSessionAction.Restart) }, place.semantics { contentDescription = name }) {
                Image(
                    painterResource(R.drawable.ar_update),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.size(RefreshIcon),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1)

@Composable
private fun Circle(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = cameraOverlay,
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Surface(
            shape = CircleShape,
            color = if (enabled) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
            contentColor =
                if (enabled) MaterialTheme.colorScheme.onPrimary else AppTheme.extraColors.textTertiary,
            modifier = Modifier.padding(InnerInset).fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center) { content() }
        }
    }
}

/** The percent in a ring; the reader is told about 25, 50 and 75 without moving the focus. */
@Composable
private fun Progress(
    percent: Int,
    modifier: Modifier,
) {
    val arc = AppTheme.extraColors.textAction
    val track = AppTheme.extraColors.separatorTranslucent
    val name = stringResource(R.string.ar_session_progress_description, percent)
    val reached = (percent / MILESTONE * MILESTONE).takeIf { it in MILESTONE until PERCENT }
    val announcement = reached?.let { stringResource(R.string.ar_session_progress_description, it) }.orEmpty()
    Box(modifier) {
        Surface(
            shape = CircleShape,
            color = cameraOverlay,
            modifier =
                Modifier.fillMaxSize().semantics(mergeDescendants = true) {
                    contentDescription = name
                    progressBarRangeInfo = ProgressBarRangeInfo(percent / PERCENT.toFloat(), 0f..1f)
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().aspectRatio(1f)) {
                    val width = ArcWidth.toPx()
                    val corner = Offset(width / 2, width / 2)
                    val ring = Size(this.size.width - width, this.size.height - width)
                    drawArc(track, TOP, FULL_CIRCLE, false, corner, ring, style = Stroke(width))
                    drawArc(arc, TOP, FULL_CIRCLE * percent / PERCENT, false, corner, ring, style = Stroke(width))
                }
                Label(stringResource(R.string.ar_session_progress, percent))
            }
        }
        Box(
            Modifier.sizeIn(minWidth = 1.dp, minHeight = 1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            },
        )
    }
}
