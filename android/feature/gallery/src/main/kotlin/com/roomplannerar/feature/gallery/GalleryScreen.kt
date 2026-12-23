package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import kotlinx.coroutines.launch

@Composable
fun GalleryRoute(
    onOpenComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    val page by viewModel.page.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(GalleryAction.ScreenShown)
        onPauseOrDispose {}
    }
    val onAction = { action: GalleryAction ->
        if (action != GalleryAction.Open) {
            viewModel.onAction(action)
        } else if (viewModel.startLaunch()) {
            onOpenComingSoon()
        }
    }
    GalleryScreen(
        page.content,
        onAction,
        modifier,
        tab = page.tab,
        launching = page.launching,
        checkingAr = page.checkingAr,
        grid = page.grid,
        query = viewModel.savedQuery,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    onAction: (GalleryAction) -> Unit,
    modifier: Modifier = Modifier,
    formats: DeviceFormats = rememberDeviceFormats(),
    tab: GalleryTab = GalleryTab.Designs,
    launching: Boolean = false,
    checkingAr: Boolean = false,
    grid: Boolean = false,
    query: String = "",
) {
    val open = { onAction(GalleryAction.Open) }
    val snackbar = remember { SnackbarHostState() }
    val texts = tab.texts
    RefreshFailedMessage((uiState as? GalleryUiState.Loaded)?.refreshFailure, texts, snackbar, onAction)
    // Every tab keeps its own scroll position, also after a visit to another screen.
    val designsScroll = rememberGalleryTabScroll()
    val scansScroll = rememberGalleryTabScroll()
    // A new query shows its count and first matches; the upper part stays as it is.
    val search =
        rememberGallerySearch(query, onAction) {
            designsScroll.list.requestScrollToItem(0)
            scansScroll.list.requestScrollToItem(0)
        }
    val scroll = if (tab == GalleryTab.Designs) designsScroll else scansScroll
    // Only a list moves the upper part; the other states always show it whole.
    val collapsible = uiState is GalleryUiState.Content && uiState.matched != 0
    val collapse = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(scroll.bar)
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    var barHeight by remember { mutableIntStateOf(0) }
    var headerHeight by remember { mutableIntStateOf(0) }
    // The connection banner sits below the upper part as it is now.
    PublishTopBannerInset(inset = with(LocalDensity.current) { headerHeight.toDp() })
    // The bar stays under the keyboard; what scrolls ends above whichever is higher.
    val barPadding = max(with(LocalDensity.current) { barHeight.toDp() }, keyboardHeight())
    HideKeyboardOnDrag(scroll.list)
    val spoken = rememberSpokenMatches((uiState as? GalleryUiState.Content)?.matched)
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GalleryTopBar(
                title = stringResource(texts.title),
                state = scroll.bar,
                collapsible = collapsible,
                onGuide = open,
                more = {
                    GalleryMore(enabled = uiState is GalleryUiState.Loaded, grid = grid) {
                        onAction(GalleryAction.ToggleView)
                        // The other view starts from the top.
                        scope.launch {
                            designsScroll.toStart(animate = false)
                            scansScroll.toStart(animate = false)
                        }
                    }
                },
                leading = { CancelSearch(search) },
                search = {
                    GallerySearchField(
                        field = search.input,
                        enabled = uiState is GalleryUiState.Loaded,
                        onFocusChange = { search.focused = it },
                    )
                },
                modifier = Modifier.onSizeChanged { headerHeight = it.height },
            )
            CompositionLocalProvider(LocalSpokenMatches provides spoken) {
                GalleryBody(
                    uiState,
                    tab,
                    formats,
                    scroll.list,
                    barPadding,
                    grid = grid,
                    launching = launching,
                    checkingAr = checkingAr,
                    listModifier = Modifier.nestedScroll(collapse.nestedScrollConnection),
                    onAction = onAction,
                )
            }
        }
        GalleryBottomBar(
            selected = tab,
            onSelect = { chosen ->
                if (chosen != tab) {
                    onAction(GalleryAction.SelectTab(chosen))
                } else {
                    // A tap on the selected tab goes back to the start of its list.
                    scope.launch { scroll.toStart(animate = !reduceMotion) }
                }
            },
            busy = if (checkingAr) R.string.gallery_checking_ar else R.string.gallery_starting.takeIf { launching },
            onOpen = open,
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height },
        )
        GallerySnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = barPadding))
    }
}

/** Stays until "Retry", a swipe, or a successful read. */
@Composable
private fun RefreshFailedMessage(
    failure: Int?,
    texts: TabTexts,
    snackbar: SnackbarHostState,
    onAction: (GalleryAction) -> Unit,
) {
    val message = stringResource(texts.refreshFailed)
    val retry = stringResource(R.string.gallery_retry)
    val currentOnAction by rememberUpdatedState(onAction)
    // The message belongs to a tab: switching tabs takes it away.
    LaunchedEffect(failure, message) {
        if (failure != null) currentOnAction(snackbar.showRetry(message, retry))
    }
}
