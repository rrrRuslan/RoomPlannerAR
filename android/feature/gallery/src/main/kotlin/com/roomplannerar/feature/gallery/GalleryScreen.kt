package com.roomplannerar.feature.gallery

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import com.roomplannerar.core.ui.snackbar.AppSnackbarHost
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.launch

@Composable
fun GalleryRoute(
    onOpenComingSoon: () -> Unit,
    /** An item of the "+" menu: the steps before AR are not the gallery's. */
    onCreate: (GalleryItemKind) -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
    /** Those steps are running: the actions show "Checking AR support" and ignore taps. */
    creating: Boolean = false,
    /** The steps are done and the AR screen is opening: "Starting" instead. */
    opening: Boolean = false,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    val page by viewModel.page.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(GalleryAction.ScreenShown)
        onPauseOrDispose {}
    }
    val openScreen by rememberUpdatedState(onOpenComingSoon)
    LaunchedEffect(viewModel) { viewModel.openScreen.collect { openScreen() } }
    val openGuide by rememberUpdatedState(onOpenGuide)
    LaunchedEffect(viewModel) { viewModel.openGuide.collect { openGuide() } }
    GalleryScreen(
        page.content,
        viewModel::onAction,
        modifier,
        tab = page.tab,
        launching = page.launching || creating || opening,
        onCreate = onCreate,
        checkingAr = page.checkingAr || creating,
        grid = page.grid,
        selected = page.selected,
        deletion = page.deletion,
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
    selected: ImmutableSet<String>? = null,
    deletion: DeletionState = DeletionState(),
    onCreate: (GalleryItemKind) -> Unit = {},
) {
    val selecting = selected != null
    EndSelectionOnBack(selecting, onAction)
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
    val barHeight = remember { mutableIntStateOf(0) }
    val headerHeight = remember { mutableIntStateOf(0) }
    // The connection banner sits below the upper part as it is now.
    HeaderBannerInset(headerHeight)
    val barPadding = rememberBottomPadding(barHeight)
    HideKeyboardOnDrag(scroll.list)
    val counterFocus = rememberCounterFocus(deletion.finished, scroll.list, onAction)
    val counterSettled = rememberCounterSettled((uiState as? GalleryUiState.Content)?.matched)
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
            GalleryTopBar(
                title = stringResource(texts.title),
                state = scroll.bar,
                collapsible = collapsible,
                onGuide = { onAction(GalleryAction.OpenGuide) },
                more = {
                    GalleryMore(
                        enabled = uiState is GalleryUiState.Loaded,
                        grid = grid,
                        canSelect = uiState is GalleryUiState.Content && uiState.matched != 0,
                        onSelectItems = { onAction(SelectionAction.Start) },
                    ) {
                        onAction(GalleryAction.ToggleView)
                        // The other view starts from the top.
                        scope.launch {
                            designsScroll.toStart(animate = false)
                            scansScroll.toStart(animate = false)
                        }
                    }
                },
                leading = { if (!selecting) CancelSearch(search) },
                onDone = { onAction(SelectionAction.End) }.takeIf { selecting },
                search = {
                    GallerySearchField(
                        field = search.input,
                        enabled = uiState is GalleryUiState.Loaded && !selecting,
                        onFocusChange = { search.focused = it },
                    )
                },
                modifier = Modifier.onSizeChanged { headerHeight.intValue = it.height },
            )
            CompositionLocalProvider(
                LocalCounterSettled provides counterSettled,
                LocalCounterFocus provides counterFocus,
            ) {
                GalleryBody(
                    uiState,
                    tab,
                    formats,
                    scroll.list,
                    barPadding,
                    grid = grid,
                    launching = launching,
                    checkingAr = checkingAr,
                    selected = selected,
                    listModifier = Modifier.nestedScroll(collapse.nestedScrollConnection),
                    onAction = onAction,
                )
            }
        }
        // Last for the screen reader, although it lies over the list.
        val bottom =
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { barHeight.intValue = it.height }
                .semantics {
                    isTraversalGroup = true
                    traversalIndex = 1f
                }
        if (selected != null) {
            val delete = { onAction(DeletionAction.Request) }
            GallerySelectionBar(selected.size, formats, onDelete = delete, modifier = bottom)
        } else {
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
                onCreate = onCreate,
                modifier = bottom,
            )
        }
        GalleryDeletionHost(deletion, formats, snackbar, onAction)
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(barPadding))
    }
}

/** "Back" leaves selection mode; choosing needs no keyboard. */
@Composable
private fun EndSelectionOnBack(
    selecting: Boolean,
    onAction: (GalleryAction) -> Unit,
) {
    val focus = LocalFocusManager.current
    LaunchedEffect(selecting) { if (selecting) focus.clearFocus() }
    BackHandler(enabled = selecting) { onAction(SelectionAction.End) }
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
