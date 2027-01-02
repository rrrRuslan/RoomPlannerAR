package com.roomplannerar.feature.arsession.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.feature.arsession.R
import com.roomplannerar.feature.arsession.cameraOverlay
import kotlinx.coroutines.delay

private const val NOTICE_MILLIS = 4_000L
private val SpinnerSize = 20.dp
private val SpinnerStroke = 2.dp

/**
 * The editor over the camera with working tracking: the message at the top, the panel at the bottom. Touches
 * elsewhere go to the scene. [card] is the place in the middle.
 */
@Composable
fun ArEditorScreen(
    uiState: ArEditorUiState,
    onAction: (ArEditorAction) -> Unit,
    modifier: Modifier = Modifier,
    card: @Composable () -> Unit = {},
) {
    NoticeTime(uiState.notice, onAction)
    Box(modifier.fillMaxSize()) {
        Announcement(uiState.announcement)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // Below the connection banner, when there is one.
            val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
            val banner = LocalTopBannerInset.current?.bannerBottom ?: 0.dp
            val top = (banner - safeTop).coerceAtLeast(0.dp) + Spacing.sm
            // Everything above the panel shares what it leaves, so the panel stays at the bottom.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.fillMaxSize().padding(Spacing.lg), Alignment.Center) { card() }
                MessageAndTip(uiState, onAction, top)
            }
            ArEditorPanel(
                panel = uiState.panel,
                addEnabled = uiState.addEnabled,
                onAction = onAction,
                modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
            )
        }
    }
}

/** The message at the top, the tip at the bottom; with both, each has half of the height at most. */
@Composable
private fun MessageAndTip(
    uiState: ArEditorUiState,
    onAction: (ArEditorAction) -> Unit,
    top: Dp,
) {
    val hasMessage = uiState.notice != null || uiState.adding || uiState.panel is EditorPanel.Pending
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(if (hasMessage) Modifier.weight(1f, fill = false).padding(top = top) else Modifier) {
            EditorMessageBox(uiState)
        }
        Box(if (uiState.tip != null) Modifier.weight(1f, fill = false).padding(bottom = Spacing.xs) else Modifier) {
            uiState.tip?.let { ArEditorTipBubble(it, onNext = { onAction(ArEditorAction.NextTip) }) }
        }
    }
}

/** The message goes after a few seconds, or later when the system asks for more time to read. */
@Composable
private fun NoticeTime(
    notice: EditorNotice?,
    onAction: (ArEditorAction) -> Unit,
) {
    val accessibility = LocalAccessibilityManager.current
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            val millis =
                accessibility?.calculateRecommendedTimeoutMillis(NOTICE_MILLIS, containsText = true)
                    ?: NOTICE_MILLIS
            delay(millis)
            currentOnAction(ArEditorAction.NoticeShown(notice.id))
        }
    }
}

/** One message at a time; it has no buttons and lets touches through, unless its text has to scroll. */
@Composable
private fun EditorMessageBox(
    uiState: ArEditorUiState,
    modifier: Modifier = Modifier,
) {
    val notice = uiState.notice?.message
    val text =
        when {
            notice != null -> stringResource(notice.text())
            uiState.adding -> stringResource(R.string.ar_editor_adding)
            uiState.panel is EditorPanel.Pending -> stringResource(R.string.ar_editor_choose_spot)
            else -> return
        }
    val spinner = notice == null && uiState.adding
    // The permanent message is read with the name of the model (the announcement).
    val announce = notice != null || uiState.adding
    val scroll = rememberScrollState()
    Row(
        modifier
            .padding(horizontal = Spacing.lg)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(cameraOverlay)
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            .semantics(mergeDescendants = true) { if (announce) liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (spinner) {
            CircularProgressIndicator(
                Modifier.size(SpinnerSize),
                color = AppTheme.extraColors.textAction,
                strokeWidth = SpinnerStroke,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

private fun EditorMessage.text() =
    when (this) {
        EditorMessage.AddFailed -> R.string.ar_editor_add_failed
        is EditorMessage.NeedsSurface -> surface.hint()
    }

private fun PlacementSurface.hint() =
    when (this) {
        PlacementSurface.FLOOR -> R.string.ar_editor_point_at_floor
        PlacementSurface.WALL -> R.string.ar_editor_point_at_wall
        PlacementSurface.CEILING -> R.string.ar_editor_point_at_ceiling
    }

/** Read out without moving the focus; nothing to see. */
@Composable
private fun Announcement(announcement: EditorAnnouncement?) {
    val text = announcement?.text().orEmpty()
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}

@Composable
private fun EditorAnnouncement.text(): String =
    when (this) {
        is EditorAnnouncement.Pending -> {
            stringResource(R.string.ar_editor_a11y_pending, name, stringResource(R.string.ar_editor_choose_spot))
        }

        EditorAnnouncement.Fits -> {
            stringResource(R.string.ar_editor_a11y_fits)
        }

        is EditorAnnouncement.DoesNotFit -> {
            stringResource(R.string.ar_editor_a11y_does_not_fit, stringResource(surface.hint()))
        }

        is EditorAnnouncement.Placed -> {
            stringResource(R.string.ar_editor_a11y_placed, name)
        }

        is EditorAnnouncement.Selected -> {
            stringResource(R.string.ar_editor_a11y_selected, name)
        }

        EditorAnnouncement.SelectionCleared -> {
            stringResource(R.string.ar_editor_a11y_selection_cleared)
        }

        is EditorAnnouncement.Removed -> {
            stringResource(R.string.ar_editor_a11y_removed, name)
        }
    }
