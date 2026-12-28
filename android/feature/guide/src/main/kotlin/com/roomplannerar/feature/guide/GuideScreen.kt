package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.TitleTopBar
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.pulse
import com.roomplannerar.core.ui.text.shrinkToKeepWords
import com.roomplannerar.core.ui.R as CoreUiR

private const val LARGE_FONT_SCALE = 1.3f
private const val SKELETON_ROWS = 4
private val RowMinHeight = 56.dp
private val TrailingSize = 24.dp
private val SkeletonTitleWidth = 80.dp
private val SkeletonTitleHeight = 20.dp

/** The menu of the guide (`docs/design/screens/user-guide.md`, section 2). */
@Composable
fun GuideScreen(
    uiState: GuideUiState,
    onAction: (GuideAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    GuideScaffold(stringResource(R.string.guide_title), { onAction(GuideAction.Back) }, modifier) {
        when (uiState) {
            GuideUiState.Starting -> {
            }

            GuideUiState.Loading -> {
                GuideSkeleton()
            }

            is GuideUiState.Offline -> {
                OfflineState(onRetry = { onAction(GuideAction.Retry) }, stillOffline = uiState.stillOffline)
            }

            GuideUiState.Error -> {
                ErrorState(onRetry = { onAction(GuideAction.Retry) })
            }

            is GuideUiState.Empty -> {
                MessageState(
                    title = stringResource(R.string.guide_empty_title),
                    message = stringResource(R.string.guide_empty_hint),
                    iconRes = R.drawable.ic_guide_help,
                )
            }

            is GuideUiState.Content -> {
                Topics(uiState, onAction)
            }
        }
    }
}

/** The bar with "Back", which every state has, over the content. */
@Composable
internal fun GuideScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        var barHeight by remember { mutableStateOf(0) }
        TitleTopBar(
            title = title,
            backLabel = stringResource(R.string.guide_back),
            onBack = onBack,
            modifier = Modifier.onSizeChanged { barHeight = it.height },
        )
        PublishTopBannerInset(with(LocalDensity.current) { barHeight.toDp() })
        Box(Modifier.fillMaxSize()) { content() }
    }
}

/** Keyed by the topic: new content keeps the scroll and the focus on the topics that stay. */
@Composable
private fun Topics(
    state: GuideUiState.Content,
    onAction: (GuideAction) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        state.sections.forEachIndexed { index, section ->
            item(key = section.section.name) {
                SectionTitle(
                    section.section,
                    // Together with the space between the items: 24 between the sections.
                    Modifier.padding(start = Spacing.lg, top = if (index == 0) 0.dp else Spacing.lg),
                )
            }
            items(section.topics, key = { it.id }) { topic ->
                TopicRow(topic) { onAction(GuideAction.OpenTopic(topic.id)) }
            }
        }
    }
}

@Composable
internal fun sectionName(section: GuideSection): String =
    stringResource(
        when (section) {
            GuideSection.Designs -> R.string.guide_section_designs
            GuideSection.Scans -> R.string.guide_section_scans
        },
    )

@Composable
private fun SectionTitle(
    section: GuideSection,
    modifier: Modifier = Modifier,
) {
    Text(
        text = sectionName(section),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

/** With a large font the icon stands above the title and there is no chevron: the title gets the whole width. */
@Composable
private fun TopicRow(
    topic: TopicUi,
    onClick: () -> Unit,
) {
    val row =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = RowMinHeight)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
    val title: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            Text(
                text = topic.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.shrinkToKeepWords(),
            )
        }
    }
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) {
        Column(row, verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically)) {
            TopicIcon(topic.iconUrl)
            title(Modifier.fillMaxWidth())
        }
    } else {
        Row(row, verticalAlignment = Alignment.CenterVertically) {
            TopicIcon(topic.iconUrl)
            title(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.sm))
            Icon(
                painter = painterResource(R.drawable.ic_guide_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(TrailingSize),
            )
        }
    }
}

/** One node for the screen reader; no pulse when motion is reduced. */
@Composable
private fun GuideSkeleton() {
    val loading = stringResource(CoreUiR.string.core_ui_loading)
    val pulse = if (rememberReduceMotion()) Modifier else Modifier.pulse()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(Spacing.lg)
                .clearAndSetSemantics { contentDescription = loading }
                .then(pulse),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val block =
            Modifier
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        Box(Modifier.width(SkeletonTitleWidth).height(SkeletonTitleHeight).then(block))
        repeat(SKELETON_ROWS) { Box(Modifier.fillMaxWidth().height(RowMinHeight).then(block)) }
    }
}
