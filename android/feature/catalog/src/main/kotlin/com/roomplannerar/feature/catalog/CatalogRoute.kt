package com.roomplannerar.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roomplannerar.core.data.catalog.ModelInsertionTarget
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
internal data object RoomsDestination

/** The property names are the keys of the saved state of [CategoryViewModel]. */
@Serializable
internal data class CategoryDestination(
    val categoryId: String,
    val roomId: String? = null,
    /** A [Surface] name: set for a replacement. */
    val surface: String? = null,
    val holdsItems: Boolean = false,
    val standsOnAnother: Boolean = false,
)

/** What the editor knows about the placed model that is replaced ("Model replacement selection"). */
data class ReplacementRequest(
    /** The category of the placed model. */
    val categoryId: String,
    val surface: Surface,
    /** Other models stand on it. */
    val holdsItems: Boolean = false,
    /** It stands on another model. */
    val standsOnAnother: Boolean = false,
)

/**
 * The catalog: rooms and categories, then the models of a category. A chosen model goes to [target] once its file is
 * ready, and [onClose] follows; [onClose] is also "Back" without a choice.
 *
 * With [replacement] the catalog is one list: the models that can take the place of a placed one.
 */
@Composable
fun CatalogRoute(
    target: ModelInsertionTarget,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    replacement: ReplacementRequest? = null,
) {
    CatalogHost(
        target = target,
        onClose = onClose,
        modifier = modifier,
        replacement = replacement,
        catalogViewModel = { hiltViewModel() },
        categoryViewModel = { hiltViewModel() },
    )
}

/** [CatalogRoute] with the view models given by the caller: tests have no Hilt graph. */
@Composable
internal fun CatalogHost(
    target: ModelInsertionTarget,
    onClose: () -> Unit,
    catalogViewModel: @Composable () -> CatalogViewModel,
    categoryViewModel: @Composable () -> CategoryViewModel,
    modifier: Modifier = Modifier,
    replacement: ReplacementRequest? = null,
) {
    val navController = rememberNavController()
    val reduceMotion = rememberReduceMotion()
    val start: Any =
        replacement?.let {
            CategoryDestination(
                categoryId = it.categoryId,
                surface = it.surface.name,
                holdsItems = it.holdsItems,
                standsOnAnother = it.standsOnAnother,
            )
        } ?: RoomsDestination
    // The card the screen reader returns to.
    var lastOpened by rememberSaveable { mutableStateOf<String?>(null) }
    NavHost(
        navController = navController,
        startDestination = start,
        modifier = modifier,
        enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn() },
        exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut() },
    ) {
        composable<RoomsDestination> {
            CatalogDestinationContent(
                viewModel = catalogViewModel(),
                returnFocusId = lastOpened,
                onOpenCategory = { categoryId, roomId ->
                    // A second tap during the transition opens nothing more.
                    if (navController.currentDestination?.hasRoute<RoomsDestination>() == true) {
                        lastOpened = categoryId
                        navController.navigate(CategoryDestination(categoryId, roomId))
                    }
                },
                onClose = onClose,
            )
        }
        composable<CategoryDestination> {
            CategoryDestinationContent(
                viewModel = categoryViewModel(),
                target = target,
                onBack = {
                    if (replacement == null) {
                        navController.popBackStack(RoomsDestination, inclusive = false)
                    } else {
                        onClose()
                    }
                },
                onInserted = onClose,
            )
        }
    }
}

@Composable
private fun CatalogDestinationContent(
    viewModel: CatalogViewModel,
    returnFocusId: String?,
    onOpenCategory: (categoryId: String, roomId: String) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    val returnFocus = remember { FocusRequester() }
    ScreenReaderFocus(returnFocus, key = Unit, enabled = returnFocusId != null && state is CatalogUiState.Content)
    CompositionLocalProvider(LocalPictureLoader provides rememberPictureLoader(viewModel)) {
        CatalogScreen(
            uiState = state,
            listState = rememberLazyListState(),
            returnFocus = returnFocus,
            returnFocusId = returnFocusId,
            onAction = { action ->
                when (action) {
                    CatalogAction.Back -> {
                        onClose()
                    }

                    is CatalogAction.OpenCategory -> {
                        val room = (state as? CatalogUiState.Content)?.selectedRoomId
                        if (room != null) onOpenCategory(action.categoryId, room)
                    }

                    else -> {
                        viewModel.onAction(action)
                    }
                }
            },
        )
    }
}

@Composable
private fun rememberPictureLoader(viewModel: CatalogViewModel): PictureLoader =
    remember(viewModel) { PictureLoader(viewModel.images.asPictureSource()) }

@Composable
private fun CategoryDestinationContent(
    viewModel: CategoryViewModel,
    target: ModelInsertionTarget,
    onBack: () -> Unit,
    onInserted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A model went to the editor: the sheet, a window of its own, must not stay over what comes next.
    var inserted by remember { mutableStateOf(false) }
    val last = rememberShownState(state)
    val shown = if (inserted) (last as? CategoryUiState.Content)?.copy(sheet = null) ?: last else last
    val listState = rememberLazyListState()
    val sheetOpen = (shown as? CategoryUiState.Content)?.sheet != null
    var noSpace by remember { mutableStateOf(false) }
    val cards = viewModel.cards.collectAsStateWithLifecycle()
    val readCards = remember(cards) { { cards.value } }
    val leave = {
        viewModel.leave()
        onBack()
    }
    BackHandler(onBack = leave)
    if (state == CategoryUiState.Gone) LaunchedEffect(Unit) { leave() }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentTarget by rememberUpdatedState(target)
    val currentOnInserted by rememberUpdatedState(onInserted)
    // Only while the screen is shown: a model that gets ready in the background waits for the user.
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.insertWhenReady { model ->
                currentTarget.insert(model)
                inserted = true
                viewModel.leave()
                currentOnInserted()
            }
        }
    }

    val snackbar = remember { SnackbarHostState() }
    var announcement by remember { mutableStateOf<String?>(null) }
    val resources = LocalResources.current
    LaunchedEffect(viewModel, lifecycle, resources) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.messages.collect { message ->
                val text =
                    when (message) {
                        CategoryMessage.OfflineDownload -> {
                            resources.getString(R.string.catalog_offline_download)
                        }

                        CategoryMessage.NoSpace -> {
                            noSpace = true
                            null
                        }

                        is CategoryMessage.DownloadFailed -> {
                            announcement = resources.getString(R.string.catalog_a11y_failed, message.name)
                            null
                        }

                        is CategoryMessage.ResultsShown -> {
                            val count = message.count
                            announcement = resources.getQuantityString(R.plurals.catalog_a11y_results, count, count)
                            null
                        }
                    }
                if (text != null) {
                    // One at a time: a new one replaces the shown one.
                    snackbar.currentSnackbarData?.dismiss()
                    launch { snackbar.showSnackbar(text) }
                }
            }
        }
    }

    NoSpaceMessage(noSpace, sheetOpen, snackbar, onShown = { noSpace = false })

    val loader = remember(viewModel) { PictureLoader(viewModel.images.asPictureSource()) }
    CompositionLocalProvider(LocalPictureLoader provides loader) {
        CategoryScreen(
            uiState = shown,
            listState = listState,
            cards = readCards,
            snackbar = snackbar,
            announcement = announcement,
            onAction = { action ->
                // Said again when the next change or failure reads the same.
                announcement = null
                // Another set of models is read from its start.
                if (action.changesResults()) listState.requestScrollToItem(0)
                if (action == CategoryAction.Back) leave() else viewModel.onAction(action)
            },
        )
    }
}

/** A category that is gone leaves with what it showed last, without its sheet. */
@Composable
private fun rememberShownState(state: CategoryUiState): CategoryUiState {
    var last by remember { mutableStateOf<CategoryUiState>(CategoryUiState.Starting) }
    if (state != CategoryUiState.Gone) {
        SideEffect { last = state }
        return state
    }
    return (last as? CategoryUiState.Content)?.copy(sheet = null) ?: last
}

/** Under the sheet the message would time out unseen: it is shown once the sheet is closed. */
@Composable
private fun NoSpaceMessage(
    pending: Boolean,
    sheetOpen: Boolean,
    snackbar: SnackbarHostState,
    onShown: () -> Unit,
) {
    val text = stringResource(R.string.catalog_no_space)
    val scope = rememberCoroutineScope()
    LaunchedEffect(pending, sheetOpen) {
        if (pending && !sheetOpen) {
            onShown()
            snackbar.currentSnackbarData?.dismiss()
            // Not in this effect: it restarts as soon as nothing is pending.
            scope.launch { snackbar.showSnackbar(text) }
        }
    }
}

private fun CategoryAction.changesResults(): Boolean =
    this == CategoryAction.ShowResults || this == CategoryAction.ClearApplied || this is CategoryAction.RemoveChip
