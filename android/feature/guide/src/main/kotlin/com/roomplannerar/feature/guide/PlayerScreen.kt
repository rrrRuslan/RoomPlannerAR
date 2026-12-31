package com.roomplannerar.feature.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.text.shrinkToKeepWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch
import com.roomplannerar.core.ui.R as CoreUiR

private const val TURN_MILLIS = 300
private const val FADE_MILLIS = 150
private const val ANNOUNCEMENT_MILLIS = 3_000L

/** Before the video (0), which stands above them on the screen. */
private const val TITLE_ORDER = -2f
private const val POSITION_ORDER = -1f
private val NavButtonSize = 56.dp
private val NavIconSize = 24.dp
internal val MinWindowHeight = 240.dp

/** Turns the pages: by the scroll of 300 ms, or a cross-fade when motion is reduced. */
private class Turner(
    val pager: PagerState,
    private val reduceMotion: Boolean,
) {
    val alpha = Animatable(1f)

    suspend fun to(page: Int) {
        if (page !in 0 until pager.pageCount) return
        if (reduceMotion) {
            alpha.snapTo(0f)
            pager.scrollToPage(page)
            alpha.animateTo(1f, tween(FADE_MILLIS))
        } else {
            pager.animateScrollToPage(page, animationSpec = tween(TURN_MILLIS))
        }
    }
}

/**
 * The player (`docs/design/screens/user-guide.md`, sections 3 and 4). [video] draws the picture of the current topic
 * into the window.
 */
@Composable
fun PlayerScreen(
    uiState: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    video: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count by rememberUpdatedState(uiState.topics.size)
    val pager = rememberPagerState(initialPage = uiState.current) { count }
    val reduceMotion = rememberReduceMotion()
    val turner = remember(pager, reduceMotion) { Turner(pager, reduceMotion) }
    val scope = rememberCoroutineScope()
    val send by rememberUpdatedState(onAction)
    LaunchedEffect(uiState.target) {
        if (uiState.target != pager.currentPage || pager.currentPageOffsetFraction != 0f) turner.to(uiState.target)
    }
    // Each time the pages stop, also on the page they started from: a turn may have been stopped by a finger.
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress to pager.settledPage }
            .filterNot { (moving, _) -> moving }
            .collect { (_, page) -> send(PlayerAction.Settled(page)) }
    }

    GuideScaffold(sectionName(uiState.section), { onAction(PlayerAction.Back) }, modifier, overMedia = true) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = turner.alpha.value },
            ) { page ->
                TopicPage(uiState, page, onAction, video)
            }
            Navigation(
                uiState = uiState,
                onPrevious = { scope.launch { turner.to(uiState.current - 1) } },
                onNext = { scope.launch { turner.to(uiState.current + 1) } },
            )
            Announcements(uiState)
        }
    }
}

/**
 * A change of topic and the appearance of a failure are said without moving the focus: a live region that shows
 * nothing, and is silent and out of reach again after a moment.
 */
@Composable
internal fun Announcements(uiState: PlayerUiState) {
    val topic =
        stringResource(R.string.guide_topic_announcement, uiState.topic.title, uiState.current + 1, uiState.topics.size)
    val failure =
        when (uiState.video.failure) {
            is VideoFailure.Offline -> stringResource(CoreUiR.string.core_ui_offline_title)
            VideoFailure.Error -> stringResource(CoreUiR.string.core_ui_error_title)
            null -> null
        }
    var said by remember { mutableStateOf("") }
    var shown by remember { mutableIntStateOf(uiState.current) }
    LaunchedEffect(uiState.current, failure) {
        val parts = listOfNotNull(topic.takeIf { shown != uiState.current }, failure)
        shown = uiState.current
        if (parts.isEmpty()) return@LaunchedEffect
        said = parts.joinToString(". ")
        delay(ANNOUNCEMENT_MILLIS)
        said = ""
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (said.isNotEmpty()) contentDescription = said
        },
    )
}

/** The window takes what the title leaves, at least 240 dp; with a large font or a failure the page scrolls. */
@Composable
private fun TopicPage(
    uiState: PlayerUiState,
    page: Int,
    onAction: (PlayerAction) -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    val topic = uiState.topics[page]
    val position = stringResource(R.string.guide_position, page + 1, uiState.topics.size)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight
        Layout(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg)
                    .semantics { isTraversalGroup = true },
            content = {
                VideoWindow(
                    title = topic.title,
                    video = if (page == uiState.current) uiState.video else null,
                    isLast = uiState.isLast,
                    onAction = onAction,
                    picture = video,
                )
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier.shrinkToKeepWords().semantics {
                            heading()
                            traversalIndex = TITLE_ORDER
                        },
                )
                // The position is shown in the row below; the screen reader meets it after the title.
                Box(
                    Modifier.size(1.dp).semantics {
                        contentDescription = position
                        traversalIndex = POSITION_ORDER
                    },
                )
            },
        ) { (window, name, spoken), constraints ->
            val gap = Spacing.lg.roundToPx()
            val width = constraints.maxWidth
            val text = name.measure(Constraints.fixedWidth(width))
            val free = maxOf(height - text.height - 3 * gap, MinWindowHeight.roundToPx())
            val frame = window.measure(Constraints(minWidth = width, maxWidth = width, minHeight = free))
            val node = spoken.measure(Constraints(maxWidth = width))
            // 16 above the window, above the title and below it.
            val top = gap + frame.height + gap
            layout(width, top + text.height + gap) {
                frame.place(0, gap)
                text.place(0, top)
                node.place(0, top + text.height)
            }
        }
    }
}

@Composable
private fun Navigation(
    uiState: PlayerUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        NavButton(R.drawable.ic_guide_chevron_left, R.string.guide_previous, !uiState.isFirst, onPrevious)
        Text(
            text = stringResource(R.string.guide_position, uiState.current + 1, uiState.topics.size),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // Read in the page, after the title.
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
        )
        NavButton(R.drawable.ic_guide_chevron_right, R.string.guide_next, !uiState.isLast, onNext)
    }
}

@Composable
private fun NavButton(
    icon: Int,
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledContentColor = AppTheme.extraColors.textTertiary,
            ),
        modifier = Modifier.size(NavButtonSize),
    ) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(NavIconSize))
    }
}
