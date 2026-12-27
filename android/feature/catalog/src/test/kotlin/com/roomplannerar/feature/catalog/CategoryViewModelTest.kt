package com.roomplannerar.feature.catalog

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.data.catalog.ReadyModel
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CopyOnWriteArrayList

class CategoryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val env by lazy { CatalogTestEnv(folder.root) }
    private val inserted = CopyOnWriteArrayList<ReadyModel>()
    private val screen = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun tearDown() {
        env.close()
    }

    private fun CategoryViewModel.content(predicate: (CategoryUiState.Content) -> Boolean = { true }) =
        uiState.await { it is CategoryUiState.Content && predicate(it) } as CategoryUiState.Content

    private fun CategoryViewModel.card(
        number: Int,
        predicate: (ModelCardState?) -> Boolean,
    ) = cards.await { predicate(it[id(number)]) }[id(number)]

    private fun CategoryViewModel.select(number: Int) = onAction(CategoryAction.SelectModel(id(number)))

    private fun CategoryViewModel.shown() = screen.launch { insertWhenReady { inserted += it } }

    private fun until(predicate: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!predicate()) {
            check(System.currentTimeMillis() < end) { "condition not reached" }
            Thread.sleep(5)
        }
    }

    private fun CategoryViewModel.act(vararg actions: CategoryAction) = actions.forEach(::onAction)

    private fun CategoryViewModel.names() = content().models.map { it.name }

    private fun CategoryViewModel.pick(
        type: String,
        vararg tags: String,
    ) {
        onAction(CategoryAction.OpenType(type))
        tags.forEach { onAction(CategoryAction.ToggleTag(it)) }
        onAction(CategoryAction.SaveType)
    }

    @Test
    fun modelCatalog_tagFiltering_applyTwoTags() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.act(CategoryAction.OpenFilter)
        viewModel.pick(MATERIAL_TYPE, LEATHER)
        viewModel.pick(COLOR_TYPE, BLACK)
        assertEquals(1, viewModel.content { it.sheet != null }.sheet?.results)
        // The grid does not change before "Show (N)".
        assertEquals(2, viewModel.content().models.size)

        viewModel.act(CategoryAction.ShowResults)
        val state = viewModel.content { it.sheet == null && it.models.size == 1 }
        assertEquals(listOf("Room", "Material", "Color"), state.chips.map { it.typeName })
    }

    @Test
    fun modelCatalog_tagFiltering_noModelMatchesTheFilter() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.act(CategoryAction.OpenFilter)
        viewModel.pick(MATERIAL_TYPE, WOOD)
        viewModel.act(CategoryAction.ShowResults)
        val state = viewModel.content { it.models.isEmpty() }
        assertEquals(listOf("kitchen", "wood"), state.chips.map { it.value })

        viewModel.act(CategoryAction.ClearApplied)
        assertEquals(3, viewModel.content { it.chips.isEmpty() }.models.size)
    }

    @Test
    fun modelCatalog_tagFiltering_closeTheFilterWithoutApplying() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.act(CategoryAction.OpenFilter)
        viewModel.pick(MATERIAL_TYPE, WOOD)
        viewModel.act(CategoryAction.CloseFilter)
        assertEquals(listOf("kitchen"), viewModel.content { it.sheet == null }.chips.map { it.value })

        // "Back" of the page of a type drops the changes of that page only.
        viewModel.act(CategoryAction.OpenFilter, CategoryAction.OpenType(MATERIAL_TYPE))
        viewModel.act(CategoryAction.ToggleTag(WOOD), CategoryAction.DiscardType)
        assertEquals(2, viewModel.content { it.sheet != null }.sheet?.results)
    }

    @Test
    fun modelCatalog_tagFiltering_roomTagOfAnInactiveRoom() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.act(CategoryAction.OpenFilter, CategoryAction.OpenType(ROOM_TYPE), CategoryAction.ToggleAll)
        val page = viewModel.content { it.sheet?.type?.allSelected == true }.sheet?.type
        assertEquals(
            listOf("kitchen" to true, "home office" to false, "bedroom" to true),
            page?.tags?.map { it.name to it.selected },
        )
        assertEquals(true, page?.tags?.single { it.name == "home office" }?.locked)
    }

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_removeATagGroupAndReopen() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.act(CategoryAction.OpenFilter)
        viewModel.pick(COLOR_TYPE, BLACK, WHITE)
        viewModel.act(CategoryAction.ShowResults)
        assertEquals(
            2,
            viewModel
                .content { it.chips.size == 2 }
                .chips
                .last()
                .count,
        )

        viewModel.act(CategoryAction.RemoveChip(COLOR_TYPE))
        assertEquals(listOf("kitchen"), viewModel.content { it.chips.size == 1 }.chips.map { it.value })

        viewModel.act(CategoryAction.RemoveChip(ROOM_TYPE))
        viewModel.content { it.chips.isEmpty() }
        viewModel.leave()
        // Opened again: the tag of the room only.
        assertEquals(
            listOf("kitchen"),
            env
                .categoryViewModel()
                .content()
                .chips
                .map { it.value },
        )
    }

    private fun replacement(
        surface: String = "Floor",
        holds: Boolean = false,
        standsOn: Boolean = false,
    ) = env.categoryViewModel(
        saved =
            SavedStateHandle(
                mapOf(
                    CATEGORY_ID_KEY to CHAIRS,
                    SURFACE_KEY to surface,
                    HOLDS_ITEMS_KEY to holds,
                    STANDS_ON_ANOTHER_KEY to standsOn,
                ),
            ),
    )

    private val mixed =
        listOf(
            Item(101, "Plain"),
            Item(102, "Holder", holds = true),
            Item(103, "Stander", standsOn = true, tags = listOf(TAG_BEDROOM)),
            Item(104, "Mirror", surface = "wall"),
        )

    @Test
    fun modelCatalog_modelReplacementSelection_replaceAWallModel() {
        env.data.snapshot.value = snapshot(mixed)
        val state = replacement(surface = "Wall").content()
        assertEquals(listOf("Mirror"), state.models.map { it.name })
        assertTrue(state.chips.isEmpty())
    }

    @Test
    fun modelCatalog_modelReplacementSelection_replaceAModelThatHoldsOtherModels() {
        env.data.snapshot.value = snapshot(mixed)
        assertEquals(listOf("Holder"), replacement(holds = true).names())
    }

    @Test
    fun modelCatalog_modelReplacementSelection_replaceAModelThatStandsOnAnotherModel() {
        env.data.snapshot.value = snapshot(mixed)
        assertEquals(listOf("Stander"), replacement(standsOn = true).names())
    }

    @Test
    fun modelCatalog_modelReplacementSelection_categoryOfThePlacedModelIsNoLongerInTheCatalog() {
        env.data.snapshot.value = snapshot(defaultItems.filterNot { it.category == CHAIRS })
        replacement().uiState.await { it is CategoryUiState.Unavailable }
    }

    @Test
    fun modelCatalog_modelReplacementSelection_replacementModelNeedsADownload() {
        val viewModel = replacement()
        viewModel.content()
        viewModel.shown()
        viewModel.select(101)
        until { inserted.isNotEmpty() }
        assertEquals(listOf(id(101)), inserted.map { it.model.id })
    }

    @Test
    fun modelCatalog_categoryModelList_openACategoryFromARoom() {
        val state = env.categoryViewModel().content()
        assertEquals("Chairs", state.title)
        assertEquals(listOf("Oslo chair", "Bergen chair"), state.models.map { it.name })
        assertEquals(listOf("kitchen"), state.chips.map { it.value })
    }

    @Test
    fun modelCatalog_categoryModelList_downloadedAndNotDownloadedModels() {
        env.store(101)
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.card(101) { it == ModelCardState.Downloaded }
        viewModel.card(102) { it == ModelCardState.NotDownloaded }
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel() {
        env.hold(101)
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.shown()
        viewModel.select(101)
        viewModel.card(101) { it is ModelCardState.Downloading }
        env.release(101)
        until { inserted.isNotEmpty() }
        assertEquals(listOf(id(101)), inserted.map { it.model.id })
        assertTrue(inserted.single().file.isFile)
    }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_cachedModelSelectedOffline() {
        env.store(101)
        env.monitor.isOnline.value = false
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.shown()
        viewModel.select(101)
        until { inserted.isNotEmpty() }
        assertTrue(env.requests.none { it.startsWith("/model/") })
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_selectionOfflineWithoutTheFile() =
        runBlocking {
            env.monitor.isOnline.value = false
            val viewModel = env.categoryViewModel()
            viewModel.content()
            viewModel.shown()
            viewModel.messages.test {
                viewModel.select(101)
                assertEquals(CategoryMessage.OfflineDownload, awaitItem())
            }
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_serverErrorShowsTheCardOnly() {
        env.failing["/model/101"] = 500
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.select(101)
        viewModel.card(101) { it is ModelCardState.Failed }
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_cardsStayAsTheyWereWhileTheScreenGoesAway() {
        env.failing["/model/101"] = 500
        val viewModel = env.categoryViewModel()
        viewModel.content()
        screen.launch { viewModel.cards.collect {} }
        viewModel.select(101)
        viewModel.card(101) { it is ModelCardState.Failed }

        viewModel.leave()

        assertTrue(viewModel.cards.value[id(101)] is ModelCardState.Failed)
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_userLeavesTheCategoryDuringDownload() {
        env.hold(101)
        val viewModel = env.categoryViewModel()
        viewModel.content()
        viewModel.shown()
        viewModel.select(101)
        viewModel.card(101) { it is ModelCardState.Downloading }
        viewModel.leave()
        env.release(101)

        val again = env.categoryViewModel()
        again.content()
        again.card(101) { it == ModelCardState.Downloaded }
        assertTrue(inserted.isEmpty())
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_readyInTheBackgroundIsInsertedOnReturnOnce() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        // No screen is collecting: the app is in the background.
        viewModel.select(101)
        viewModel.card(101) { it == ModelCardState.Downloaded }
        viewModel.shown()
        viewModel.shown()
        until { inserted.isNotEmpty() }
        viewModel.select(101)
        Thread.sleep(100)
        assertEquals(1, inserted.size)
    }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_filterAndCategorySurviveAKilledProcessDuringDownload() {
        val saved = SavedStateHandle(mapOf(CATEGORY_ID_KEY to CHAIRS, ROOM_ID_KEY to KITCHEN))
        env.hold(102)
        val viewModel = env.categoryViewModel(saved = saved)
        viewModel.content()
        viewModel.onAction(CategoryAction.ClearApplied)
        viewModel.content { it.models.size == 3 }
        viewModel.select(102)
        viewModel.card(102) { it is ModelCardState.Downloading }

        // A new process: the saved state only.
        env.downloads = env.newDownloads()
        val restored =
            env.categoryViewModel(
                saved = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }),
            )
        val state = restored.content()
        assertEquals("Chairs", state.title)
        assertEquals(3, state.models.size)
        assertTrue(state.chips.isEmpty())
        restored.card(102) { it == ModelCardState.NotDownloaded }
    }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_goneCategoryReturnsToTheCatalog() {
        val viewModel = env.categoryViewModel()
        viewModel.content()
        env.data.snapshot.value = snapshot(defaultItems.filterNot { it.category == CHAIRS })
        viewModel.uiState.await { it == CategoryUiState.Gone }
    }

    @Test
    fun modelCatalog_catalogAvailabilityStates_withoutTheTagDocumentAllModelsWithoutChips() {
        env.data.snapshot.value = snapshot(withTags = false)
        val viewModel = env.categoryViewModel()
        val state = viewModel.content { !it.canFilter }

        assertEquals(3, state.models.size)
        assertTrue(state.chips.isEmpty())

        // The tag of the room was remembered.
        env.data.snapshot.value = snapshot()
        assertEquals(listOf("kitchen"), viewModel.content { it.canFilter }.chips.map { it.value })
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_failureOfAHiddenCardIsSaid() {
        env.failing["/model/103"] = 500
        val viewModel = env.categoryViewModel()
        viewModel.content()
        val said = CopyOnWriteArrayList<CategoryMessage>()
        screen.launch { viewModel.messages.collect { said += it } }

        // The kitchen chip hides the bedroom chair.
        viewModel.select(103)

        until { CategoryMessage.DownloadFailed("Tromso chair") in said }
    }

    private fun replacement() =
        env.categoryViewModel(
            saved = SavedStateHandle(mapOf(CATEGORY_ID_KEY to CHAIRS, SURFACE_KEY to Surface.Floor.name)),
        )

    @Test
    fun modelCatalog_catalogAvailabilityStates_replacementOfflineWithoutDataOffersRetry() {
        env.monitor.isOnline.value = false
        env.data.snapshot.value = emptySnapshot(PartFailure.Offline)
        val viewModel = replacement()
        viewModel.uiState.await { it == CategoryUiState.Offline() }

        viewModel.act(CategoryAction.Retry)
        viewModel.uiState.await { it == CategoryUiState.Offline(stillOffline = true) }

        env.monitor.isOnline.value = true
        env.data.snapshot.value = snapshot()
        viewModel.content()
    }

    @Test
    fun modelCatalog_catalogAvailabilityStates_replacementAfterAServerErrorOffersRetry() {
        env.data.snapshot.value = emptySnapshot(PartFailure.Server)
        val viewModel = replacement()
        viewModel.uiState.await { it == CategoryUiState.Error }

        viewModel.act(CategoryAction.Retry)
        until { env.data.refreshes > 0 }
        env.data.snapshot.value = snapshot()
        viewModel.content()
    }
}
