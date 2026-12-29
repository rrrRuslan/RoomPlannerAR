package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.TitleTopBar
import com.roomplannerar.core.ui.accessibility.rememberScreenReaderOn
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.text.shrinkToKeepWords
import kotlinx.coroutines.delay

private const val LARGE_FONT_SCALE = 1.3f
private const val SCREEN_READER_SETTLE_MILLIS = 700L

/** The "Privacy" row, for the focus on the way back from its screen. */
internal const val PRIVACY_FOCUS = "privacy"
internal val RowMinHeight = 56.dp
private val TrailingSize = 24.dp

/** The menu of the guide (`docs/design/screens/user-guide.md`, section 2). */
@Composable
fun GuideScreen(
    uiState: GuideUiState,
    onAction: (GuideAction) -> Unit,
    modifier: Modifier = Modifier,
    /** The topic to put the focus of the screen reader on: the one the player was left on. */
    focusTopic: String? = null,
    onFocused: () -> Unit = {},
) {
    GuideScaffold(stringResource(R.string.guide_title), { onAction(GuideAction.Back) }, modifier) {
        Menu(uiState, onAction, focusTopic, onFocused)
    }
}

/** The bar with "Back", which every state has, over the content. */
@Composable
internal fun GuideScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Over a video the banner is dark in both themes. */
    overMedia: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        var barHeight by remember { mutableIntStateOf(0) }
        TitleTopBar(
            title = title,
            backLabel = stringResource(R.string.guide_back),
            onBack = onBack,
            modifier = Modifier.onSizeChanged { barHeight = it.height },
        )
        PublishTopBannerInset(with(LocalDensity.current) { barHeight.toDp() }, overMedia = overMedia)
        Box(Modifier.fillMaxSize()) { content() }
    }
}

/**
 * The menu in every state is one list, so that "Privacy", its last section, stays the same row, with its focus, when
 * the state changes. Without content the state takes the height the section leaves, and at least its own.
 */
@Composable
private fun Menu(
    state: GuideUiState,
    onAction: (GuideAction) -> Unit,
    focusTopic: String?,
    onFocused: () -> Unit,
) {
    val content = state is GuideUiState.Content
    // The content has a position of its own, which starts at the top: the list would otherwise keep in view the row
    // that was first before the content, "Privacy".
    val list = key(content) { rememberLazyListState() }
    val focus = remember { FocusRequester() }
    // Only with a screen reader or a switch: for a touch user a focused row would be a highlight out of nowhere.
    val target = focusTopic.takeIf { rememberScreenReaderOn() }
    LaunchedEffect(target, content) {
        if (target == null) return@LaunchedEffect
        val index = state.itemIndexOf(target)
        if (index >= 0) {
            if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
            // The screen reader picks "Back" of the new screen first; a request made before that is lost.
            delay(SCREEN_READER_SETTLE_MILLIS)
            withFrameNanos {}
            focus.requestFocus()
        }
        onFocused()
    }
    var titleHeight by remember { mutableIntStateOf(0) }
    var rowHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // What the section and the gaps around it leave of the screen.
        val section = with(LocalDensity.current) { (titleHeight + rowHeight).toDp() }
        val free = (maxHeight - section - Spacing.sm * 2 - Spacing.lg).coerceAtLeast(0.dp)
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = if (content) Spacing.lg else 0.dp, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (state is GuideUiState.Content) {
                sections(state, target, focus, onAction)
            } else if (state != GuideUiState.Starting) {
                item(key = "state") { MenuState(state, onAction, free) }
            }
            item(key = "privacy-title") {
                SectionTitle(
                    stringResource(R.string.guide_section_privacy),
                    Modifier
                        .onSizeChanged { titleHeight = it.height }
                        .padding(start = Spacing.xxl, end = Spacing.lg, top = if (content) Spacing.lg else 0.dp),
                )
            }
            item(key = PRIVACY_FOCUS) {
                MenuRow(
                    title = stringResource(R.string.guide_privacy_row),
                    icon = { LockIcon() },
                    modifier =
                        Modifier
                            .focusTarget(target == PRIVACY_FOCUS, focus)
                            .onSizeChanged { rowHeight = it.height }
                            .padding(horizontal = Spacing.lg),
                    onClick = { onAction(GuideAction.OpenPrivacy) },
                )
            }
        }
    }
}

/** Keyed by the topic: new content keeps the scroll and the focus on the topics that stay. */
private fun LazyListScope.sections(
    state: GuideUiState.Content,
    target: String?,
    focus: FocusRequester,
    onAction: (GuideAction) -> Unit,
) {
    state.sections.forEachIndexed { index, section ->
        item(key = section.section.name) {
            SectionTitle(
                sectionName(section.section),
                // Together with the space between the items: 24 between the sections.
                Modifier.padding(start = Spacing.xxl, end = Spacing.lg, top = if (index == 0) 0.dp else Spacing.lg),
            )
        }
        items(section.topics, key = { it.id }) { topic ->
            MenuRow(
                title = topic.title,
                icon = { TopicIcon(topic.iconUrl) },
                modifier = Modifier.focusTarget(topic.id == target, focus).padding(horizontal = Spacing.lg),
                onClick = { onAction(GuideAction.OpenTopic(topic.id)) },
            )
        }
    }
}

/**
 * The focus target stays once given: removing it would drop the focus again. A clickable node takes no focus in touch
 * mode, so it is made focusable.
 */
@Composable
private fun Modifier.focusTarget(
    isTarget: Boolean,
    focus: FocusRequester,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    if (isTarget) focused = true
    return if (focused) focusRequester(focus).focusProperties { canFocus = true } else this
}

@Composable
private fun MenuState(
    state: GuideUiState,
    onAction: (GuideAction) -> Unit,
    free: Dp,
) {
    val retry = { onAction(GuideAction.Retry) }
    val modifier = Modifier.heightIn(min = free)
    when (state) {
        GuideUiState.Loading -> {
            GuideSkeleton()
        }

        is GuideUiState.Offline -> {
            OfflineState(retry, modifier, stillOffline = state.stillOffline, scrolls = false)
        }

        GuideUiState.Error -> {
            ErrorState(retry, modifier, scrolls = false)
        }

        GuideUiState.Empty -> {
            MessageState(
                title = stringResource(R.string.guide_empty_title),
                message = stringResource(R.string.guide_empty_hint),
                iconRes = R.drawable.ic_guide_help,
                modifier = modifier,
                scrolls = false,
            )
        }

        GuideUiState.Starting, is GuideUiState.Content -> {
        }
    }
}

/** The place in the list: a title before the topics of each section, "Privacy" at the end. */
private fun GuideUiState.itemIndexOf(target: String): Int {
    val sections = (this as? GuideUiState.Content)?.sections.orEmpty()
    // The keys of the list, as [Menu] builds it.
    val keys =
        buildList {
            sections.forEach { section ->
                add(section.section.name)
                section.topics.forEach { add(it.id) }
            }
            if (this@itemIndexOf !is GuideUiState.Content && this@itemIndexOf != GuideUiState.Starting) add("state")
            add("privacy-title")
            add(PRIVACY_FOCUS)
        }
    return keys.indexOf(target)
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
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

/** With a large font the icon stands above the title and there is no chevron: the title gets the whole width. */
@Composable
private fun MenuRow(
    title: String,
    icon: @Composable () -> Unit,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val row =
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = RowMinHeight)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
    val label: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.shrinkToKeepWords(),
            )
        }
    }
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) {
        Column(row, verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically)) {
            icon()
            label(Modifier.fillMaxWidth())
        }
    } else {
        Row(row, verticalAlignment = Alignment.CenterVertically) {
            icon()
            label(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.sm))
            Icon(
                painter = painterResource(R.drawable.ic_guide_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(TrailingSize),
            )
        }
    }
}

@Composable
private fun LockIcon() {
    Icon(
        painter = painterResource(R.drawable.ic_guide_lock),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(TrailingSize),
    )
}
