package com.roomplannerar.feature.catalog

import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.testing.MainDispatcherRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private var env: CatalogTestEnv? = null

    private fun env(create: () -> CatalogTestEnv) = create().also { env = it }

    @After
    fun tearDown() {
        env?.close()
    }

    private fun CatalogViewModel.content(predicate: (CatalogUiState.Content) -> Boolean = { true }) =
        uiState.await { it is CatalogUiState.Content && predicate(it) } as CatalogUiState.Content

    @Test
    fun modelCatalog_roomSelection_activeRoomsFirstAndTheFirstActiveSelected() {
        val env = env { CatalogTestEnv(folder.root) }
        val state = env.catalogViewModel().content()
        assertEquals(listOf("Kitchen", "Bedroom", "Home office"), state.rooms.map { it.name })
        assertEquals(KITCHEN, state.selectedRoomId)
    }

    @Test
    fun modelCatalog_roomSelection_switchRoom() {
        val env = env { CatalogTestEnv(folder.root, snapshot(defaultItems.filterNot { it.category == TABLES })) }
        val viewModel = env.catalogViewModel()
        viewModel.content()
        viewModel.onAction(CatalogAction.SelectRoom(BEDROOM))
        val state = viewModel.content { it.selectedRoomId == BEDROOM }
        assertEquals(listOf("Sofas"), state.categories.map { it.name })
    }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_tapOnAnInactiveRoom() {
        val env = env { CatalogTestEnv(folder.root) }
        val viewModel = env.catalogViewModel()
        viewModel.content()
        viewModel.onAction(CatalogAction.SelectRoom(OFFICE))
        assertEquals(KITCHEN, viewModel.content().selectedRoomId)
    }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_inactiveAndEmptyCategories() {
        val env = env { CatalogTestEnv(folder.root, snapshot(defaultItems.filterNot { it.category == TABLES })) }
        val state = env.catalogViewModel().content()
        assertEquals(
            listOf("Chairs" to false, "Tables" to true, "Islands" to true, "Sofas" to false),
            state.categories.map { it.name to it.comingSoon },
        )
    }

    @Test
    fun modelCatalog_catalogAvailabilityStates_offlineRetryKeepsOfflineWithAHint() {
        val env = env { CatalogTestEnv(folder.root, emptySnapshot(PartFailure.Offline), online = false) }
        val viewModel = env.catalogViewModel()
        viewModel.uiState.await { it == CatalogUiState.Offline() }
        viewModel.onAction(CatalogAction.Retry)
        viewModel.uiState.await { it == CatalogUiState.Offline(stillOffline = true) }
        assertEquals(0, env.data.refreshes)
    }

    @Test
    fun modelCatalog_catalogAvailabilityStates_catalogOpenedAfterAServerError() {
        val env = env { CatalogTestEnv(folder.root, emptySnapshot(PartFailure.Server)) }
        val viewModel = env.catalogViewModel()
        viewModel.uiState.await { it == CatalogUiState.Error }
        viewModel.onAction(CatalogAction.Retry)
        assertTrue(env.data.refreshes > 0)
        env.data.attemptActive.value = true
        viewModel.uiState.await { it == CatalogUiState.Loading }
        env.data.snapshot.value = snapshot()
        env.data.attemptActive.value = false
        viewModel.content()
    }

    @Test
    fun modelCatalog_catalogAvailabilityStates_validEmptyCatalog() {
        val env = env { CatalogTestEnv(folder.root, snapshot(emptyList())) }
        env.catalogViewModel().uiState.await { it == CatalogUiState.Empty }
    }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_refreshedDataArrivesWhileTheCatalogIsOpen() {
        val env = env { CatalogTestEnv(folder.root) }
        val viewModel = env.catalogViewModel()
        viewModel.content()
        viewModel.onAction(CatalogAction.SelectRoom(BEDROOM))
        viewModel.content { it.selectedRoomId == BEDROOM }
        val more = defaultItems + Item(106, "Vik sofa", category = SOFAS)
        env.data.snapshot.value = snapshot(more, menuJson())
        viewModel.onAction(CatalogAction.SelectRoom(KITCHEN))
        // The table of the new data: its category is open now.
        viewModel.content { state -> state.categories.any { it.name == "Tables" && !it.comingSoon } }
        viewModel.onAction(CatalogAction.SelectRoom(BEDROOM))
        viewModel.content { it.selectedRoomId == BEDROOM }

        env.data.snapshot.value = snapshot(more, menuJson(bedroomActive = false))
        viewModel.content { it.selectedRoomId == KITCHEN }
    }
}
