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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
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
)

/**
 * The catalog: rooms and categories, then the models of a category. A chosen model goes to [target] once its file is
 * ready, and [onClose] follows; [onClose] is also "Back" without a choice.
 */
@Composable
fun CatalogRoute(
    target: ModelInsertionTarget,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CatalogHost(
        target = target,
        onClose = onClose,
        modifier = modifier,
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
) {
    val navController = rememberNavController()
    val reduceMotion = rememberReduceMotion()
    NavHost(
        navController = navController,
        startDestination = RoomsDestination,
        modifier = modifier,
        enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn() },
        exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut() },
    ) {
        composable<RoomsDestination> {
            CatalogDestinationContent(
                viewModel = catalogViewModel(),
                onOpenCategory = { categoryId, roomId ->
                    // A second tap during the transition opens nothing more.
                    if (navController.currentDestination?.hasRoute<RoomsDestination>() == true) {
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
                onBack = { navController.popBackStack(RoomsDestination, inclusive = false) },
                onInserted = onClose,
            )
        }
    }
}

@Composable
private fun CatalogDestinationContent(
    viewModel: CatalogViewModel,
    onOpenCategory: (categoryId: String, roomId: String) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    CompositionLocalProvider(LocalPictureLoader provides rememberPictureLoader(viewModel)) {
        CatalogScreen(
            uiState = state,
            listState = rememberLazyListState(),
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
                        CategoryMessage.OfflineDownload -> resources.getString(R.string.catalog_offline_download)
                        CategoryMessage.NoSpace -> resources.getString(R.string.catalog_no_space)
                        is CategoryMessage.ResultsShown -> null
                    }
                if (text != null) {
                    // One at a time: a new one replaces the shown one.
                    snackbar.currentSnackbarData?.dismiss()
                    launch { snackbar.showSnackbar(text) }
                }
            }
        }
    }

    val loader = remember(viewModel) { PictureLoader(viewModel.images.asPictureSource()) }
    CompositionLocalProvider(LocalPictureLoader provides loader) {
        CategoryScreen(
            uiState = state,
            cards = readCards,
            snackbar = snackbar,
            announcement = announcement,
            onAction = { action -> if (action == CategoryAction.Back) leave() else viewModel.onAction(action) },
        )
    }
}
