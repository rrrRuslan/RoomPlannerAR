package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.accessibility.focusOnEntryForScreenReader
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.onetime.OneTimeButton
import com.roomplannerar.core.ui.text.shrinkToKeepWords

/** Before the video (0), which stands above the title on the screen. */
private const val TITLE_ORDER = -1f

/**
 * The intro video of onboarding (`onboarding-and-consent.md`, section 5): the window of the player with one topic, no
 * bar, no other topics and no full screen. "Skip" is at the bottom in every state; [uiState] is null until the topic
 * is read. After the end it becomes the yellow action, with the same words.
 */
@Composable
fun IntroVideoScreen(
    uiState: PlayerUiState?,
    onAction: (PlayerAction) -> Unit,
    onSkip: () -> Unit,
    video: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Over the video the banner is dark in both themes.
    PublishTopBannerInset(0.dp, overMedia = true)
    val title = uiState?.topic?.title.orEmpty()
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .semantics { if (title.isNotEmpty()) paneTitle = title }
            .guideInsets(),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) { WindowAndTitle(uiState, onAction, video) }
        OneTimeButton(
            text = stringResource(R.string.onboarding_skip),
            onClick = onSkip,
            primary = uiState?.video?.ended == true,
            modifier = Modifier.padding(Spacing.lg),
        )
        if (uiState != null) Announcements(uiState)
    }
}

/** The window takes what the title leaves, at least 240 dp; when that does not fit, both scroll. */
@Composable
private fun WindowAndTitle(
    uiState: PlayerUiState?,
    onAction: (PlayerAction) -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    val title = uiState?.topic?.title.orEmpty()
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
                    title = title,
                    video = uiState?.video ?: VideoUiState(),
                    isLast = true,
                    onAction = onAction,
                    picture = video,
                    fullScreen = false,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier =
                        if (title.isEmpty()) {
                            Modifier
                        } else {
                            Modifier.focusOnEntryForScreenReader().shrinkToKeepWords().semantics {
                                heading()
                                traversalIndex = TITLE_ORDER
                            }
                        },
                )
            },
        ) { (window, name), constraints ->
            val gap = Spacing.lg.roundToPx()
            val width = constraints.maxWidth
            val text = name.measure(Constraints.fixedWidth(width))
            // 16 above the window and above the title.
            val free = maxOf(height - text.height - 2 * gap, MinWindowHeight.roundToPx())
            val frame = window.measure(Constraints(minWidth = width, maxWidth = width, minHeight = free))
            layout(width, gap + frame.height + gap + text.height) {
                frame.place(0, gap)
                text.place(0, gap + frame.height + gap)
            }
        }
    }
}
