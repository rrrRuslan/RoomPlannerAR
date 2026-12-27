package com.roomplannerar.feature.catalog

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.data.catalog.ReadyModel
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
}
