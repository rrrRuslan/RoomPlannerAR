package com.roomplannerar.core.data.catalog

import app.cash.turbine.test
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.network.ApiOrigin
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@Suppress("StringShouldBeRawString")
class CatalogRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val online = MutableStateFlow(true)
    private val connectivity = mockk<ConnectivityMonitor> { every { isOnline } returns online }

    private fun repository(
        data: FakeLaunchData,
        selection: RoomSelectionStore = MemorySelection(),
    ) = CatalogRepository(
        data,
        selection,
        ManualRetryPolicy(connectivity),
        ApiOrigin.of(HOST),
        CoroutineScope(Dispatchers.Unconfined),
        Dispatchers.Unconfined,
    )

    private suspend fun CatalogRepository.content() = state.first() as CatalogState.Content

    private fun CatalogState.Content.category(id: String) = selectedRoom.categories.single { it.id == id }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_catalogOpenedWithFreshData() =
        runTest {
            val data = FakeLaunchData(snapshotOf())
            val content = repository(data).content()
            assertEquals(listOf("Kitchen", "Bedroom", "Home office"), content.catalog.rooms.map { it.name })
            assertEquals(0, data.refreshCount)
        }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_refreshedDataArrivesWhileTheCatalogIsOpen() =
        runTest {
            val data = FakeLaunchData(snapshotOf(fresh = false))
            val repository = repository(data)
            repository.state.test {
                val first = awaitItem() as CatalogState.Content
                repository.selectRoom(first.catalog.rooms.single { it.id == BEDROOM })
                assertEquals(BEDROOM, (awaitItem() as CatalogState.Content).selectedRoom.id)
                val filter = CategoryFilter(applied = setOf(BLACK))

                data.snapshot.value = snapshotOf(models = modelsJson(modelJson(101), modelJson(102, category = SOFAS)))

                val updated = awaitItem() as CatalogState.Content
                assertEquals(BEDROOM, updated.selectedRoom.id)
                assertEquals(listOf(uuid(102)), updated.category(SOFAS).models.map { it.id })
                assertEquals(SOFAS, updated.catalog.openableCategory(SOFAS)?.id)
                assertEquals(filter, filter.reconcile(updated.catalog.tagTypes))
            }
        }

    @Test
    fun modelCatalog_catalogItemsWithoutRequiredDataAreHidden_itemsWithoutANameOrPlatformFileAreHidden() =
        runTest {
            val models =
                modelsJson(
                    modelJson(101),
                    modelJson(102, name = null),
                    modelJson(103, name = " "),
                    modelJson(104, android = null),
                    modelJson(105, android = fileJson(size = 0)),
                    modelJson(106, android = fileJson(size = 209_715_201)),
                    modelJson(107, android = fileJson(sha = "AB".repeat(32))),
                    modelJson(108, android = fileJson(url = "http://api.test/a")),
                    modelJson(109, android = fileJson(url = "https://other.test/a")),
                    modelJson(110, version = 0),
                    modelJson(111, surface = "roof"),
                    modelJson(112, name = "n".repeat(101)),
                )
            val menu =
                menuJson(
                    roomJson(uuid(4), null, categories = listOf(CHAIRS)),
                    roomJson(KITCHEN, "Kitchen", categories = listOf(CHAIRS, uuid(19))),
                    categories = listOf(categoryJson(CHAIRS, "Chairs"), categoryJson(uuid(19), "")),
                )
            val content = repository(FakeLaunchData(snapshotOf(menu, models))).content()
            assertEquals(listOf("Kitchen"), content.catalog.rooms.map { it.name })
            assertEquals(listOf(CHAIRS), content.selectedRoom.categories.map { it.id })
            assertEquals(listOf(uuid(101)), content.category(CHAIRS).models.map { it.id })
        }

    @Test
    fun modelCatalog_catalogItemsWithoutRequiredDataAreHidden_androidClientGetsAnAndroidModelFile() =
        runTest {
            val file = fileJson("$HOST/android.glb", size = 7)
            val models = modelsJson(modelJson(101, android = file))
            val content = repository(FakeLaunchData(snapshotOf(models = models))).content()
            val model = content.category(CHAIRS).models.single()
            assertEquals(ModelFileSpec("$HOST/android.glb", 7, SHA), model.file)
            assertEquals(Placement(Surface.Floor, canHoldItems = false, canBePlacedOnItem = false), model.placement)
        }

    @Test
    fun modelCatalog_catalogItemsWithoutRequiredDataAreHidden_typeWithoutShownTagsIsHidden() =
        runTest {
            val tags =
                """{"tagTypes":[{"id":"$ROOM_TYPE","name":"Room","isRoom":true},{"id":"$COLOR_TYPE","name":"Color"}],
                "tags":[{"id":"$BLACK","typeId":"$COLOR_TYPE"},
                {"id":"$TAG_KITCHEN","name":"kitchen","typeId":"$ROOM_TYPE"}]}"""
            val content = repository(FakeLaunchData(snapshotOf(tags = tags))).content()
            assertEquals(listOf(ROOM_TYPE), content.catalog.tagTypes.map { it.id })
            val withoutTags = repository(FakeLaunchData(snapshotOf(tags = null))).content()
            assertTrue(withoutTags.catalog.tagTypes.isEmpty())
        }

    @Test
    fun modelCatalog_catalogAvailabilityStates_catalogOpenedAfterContinueWithoutDataOffline() =
        runTest {
            online.value = false
            val data = FakeLaunchData(snapshotOf(menu = null, models = null, failure = PartFailure.Offline))
            val repository = repository(data)
            assertEquals(CatalogState.Offline, repository.state.first())
            assertEquals(ManualRetryDecision.StillOffline, repository.retry())
            assertEquals(0, data.refreshCount)
            assertEquals(CatalogState.Offline, repository.state.first())
        }

    @Test
    fun modelCatalog_catalogAvailabilityStates_catalogOpenedAfterAServerError() =
        runTest {
            val data = FakeLaunchData(snapshotOf(menu = null, models = null, failure = PartFailure.Server))
            val repository = repository(data)
            data.onRefresh = {
                data.attemptActive.value = true
                snapshotOf().also {
                    data.snapshot.value = it
                    data.attemptActive.value = false
                }
            }
            repository.state.test {
                assertEquals(CatalogState.Error, awaitItem())
                repository.retry()
                assertEquals(CatalogState.Loading, awaitItem())
                assertTrue(expectMostRecentItem() is CatalogState.Content || awaitItem() is CatalogState.Content)
            }
            assertEquals(1, data.refreshCount)
        }

    @Test
    fun modelCatalog_catalogAvailabilityStates_validEmptyCatalog() =
        runTest {
            val noModels = repository(FakeLaunchData(snapshotOf(models = modelsJson())))
            assertEquals(CatalogState.Empty, noModels.state.first())
            val noRooms = menuJson(roomJson(KITCHEN, "Kitchen", active = false, categories = listOf(CHAIRS)))
            assertEquals(CatalogState.Empty, repository(FakeLaunchData(snapshotOf(noRooms))).state.first())
        }

    @Test
    fun modelCatalog_roomSelection_switchRoom() =
        runTest {
            val repository = repository(FakeLaunchData(snapshotOf()))
            val first = repository.content()
            assertEquals(KITCHEN, first.selectedRoom.id)
            repository.selectRoom(first.catalog.rooms.single { it.id == BEDROOM })
            assertEquals(
                listOf(SOFAS),
                repository
                    .content()
                    .selectedRoom.categories
                    .map { it.id },
            )
        }

    @Test
    fun modelCatalog_roomSelection_selectedRoomIsRestoredAfterRelaunch() =
        runTest {
            val file = File(folder.root, "catalog/selected-room")
            val data = FakeLaunchData(snapshotOf())
            val first = repository(data, FileRoomSelectionStore(file))
            first.selectRoom(
                first
                    .content()
                    .catalog.rooms
                    .single { it.id == BEDROOM },
            )
            assertEquals(BEDROOM, repository(data, FileRoomSelectionStore(file)).content().selectedRoom.id)
        }

    @Test
    fun modelCatalog_roomSelection_rememberedRoomIsNoLongerAvailable() =
        runTest {
            val gone = repository(FakeLaunchData(snapshotOf()), MemorySelection(uuid(99)))
            assertEquals(KITCHEN, gone.content().selectedRoom.id)
            val inactive = repository(FakeLaunchData(snapshotOf()), MemorySelection(OFFICE))
            assertEquals(KITCHEN, inactive.content().selectedRoom.id)
        }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_tapOnAnInactiveCategory() =
        runTest {
            val models = modelsJson(modelJson(101, category = ISLANDS), modelJson(102))
            val content = repository(FakeLaunchData(snapshotOf(models = models))).content()
            assertTrue(content.category(ISLANDS).comingSoon)
            assertEquals(null, content.catalog.openableCategory(ISLANDS))
        }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_tapOnAnInactiveRoom() =
        runTest {
            val selection = MemorySelection()
            val repository = repository(FakeLaunchData(snapshotOf()), selection)
            val office =
                repository
                    .content()
                    .catalog.rooms
                    .single { it.id == OFFICE }
            assertFalse(office.available)
            repository.selectRoom(office)
            assertEquals(KITCHEN, repository.content().selectedRoom.id)
            assertEquals(null, selection.value)
        }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_activeCategoryWithoutModels() =
        runTest {
            val content = repository(FakeLaunchData(snapshotOf())).content()
            assertTrue(content.category(TABLES).comingSoon)
            assertFalse(content.category(CHAIRS).comingSoon)
            assertEquals(null, content.catalog.openableCategory(TABLES))
        }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_parsedOnceAndANewScreenGetsTheLatestState() =
        runTest {
            val repository = repository(FakeLaunchData(snapshotOf()))
            val first = repository.content()
            repository.selectRoom(first.catalog.rooms.single { it.id == BEDROOM })
            val second = repository.content()
            assertEquals(BEDROOM, second.selectedRoom.id)
            assertSame(first.catalog, second.catalog)
        }

    @Test
    fun modelCatalog_roomSelection_theLastChoiceIsSavedWhateverTheScreenDoes() =
        runTest {
            val selection = MemorySelection()
            val io = StandardTestDispatcher(testScheduler)
            val repository =
                CatalogRepository(
                    FakeLaunchData(snapshotOf()),
                    selection,
                    ManualRetryPolicy(connectivity),
                    ApiOrigin.of(HOST),
                    backgroundScope,
                    io,
                )
            val rooms = (repository.state.first() as CatalogState.Content).catalog.rooms
            repository.selectRoom(rooms.single { it.id == BEDROOM })
            repository.selectRoom(rooms.single { it.id == KITCHEN })
            repository.selectRoom(rooms.single { it.id == BEDROOM })
            advanceTimeBy(1)
            runCurrent()
            assertEquals(BEDROOM, selection.value)
        }

    @Test
    fun modelCatalog_roomSelection_theShownReplacementStaysForTheSession() =
        runTest {
            val selection = MemorySelection(OFFICE) // inactive now
            val data = FakeLaunchData(snapshotOf())
            val repository = repository(data, selection)
            assertEquals(KITCHEN, repository.content().selectedRoom.id)

            val officeBack = menuJson(*defaultRooms.map { it.replace("false", "true") }.toTypedArray())
            data.snapshot.value = snapshotOf(officeBack)

            val content = repository.content()
            assertTrue(
                content.catalog.rooms
                    .single { it.id == OFFICE }
                    .available,
            )
            assertEquals(KITCHEN, content.selectedRoom.id)
            assertEquals(OFFICE, selection.value)
            assertEquals(OFFICE, repository(data, selection).content().selectedRoom.id) // after a relaunch
        }

    @Test
    fun modelCatalog_roomSelection_theChoiceIsWrittenAtomically() =
        runTest {
            val file = File(folder.root, "catalog/selected-room")
            val store = FileRoomSelectionStore(file)
            store.write(KITCHEN)
            File(file.path + ".tmp").mkdir() // the next write cannot create its temporary file
            store.write(BEDROOM)
            assertEquals(KITCHEN, store.read())
        }

    @Test
    fun modelCatalog_catalogItemsWithoutRequiredDataAreHidden_flagsOfAModelThatIsNotOnTheFloorAreFalse() =
        runTest {
            val flags = """"surface":"wall","canHoldItems":true,"canBePlacedOnItem":true"""
            val models = modelsJson(modelJson(101).replace("\"surface\":\"floor\"", flags))
            val model =
                repository(
                    FakeLaunchData(snapshotOf(models = models)),
                ).content().category(CHAIRS).models.single()
            assertEquals(Placement(Surface.Wall, canHoldItems = false, canBePlacedOnItem = false), model.placement)
        }

    @Test
    fun modelCatalog_tagFiltering_onlyTagsOfARoomTypeAreLocked() =
        runTest {
            val menu =
                menuJson(
                    roomJson(KITCHEN, "Kitchen", categories = listOf(CHAIRS)),
                    roomJson(OFFICE, "Office", active = false, tagId = WOOD),
                )
            val content = repository(FakeLaunchData(snapshotOf(menu))).content()
            assertFalse(
                content.catalog.tagTypes
                    .flatMap { it.tags }
                    .single { it.id == WOOD }
                    .locked,
            )
        }

    @Test
    fun modelCatalog_catalogItemsWithoutRequiredDataAreHidden_theFirstOfDuplicateCategoriesStays() =
        runTest {
            val categories = listOf(categoryJson(CHAIRS, "First"), categoryJson(CHAIRS, "Second"))
            val menu = menuJson(roomJson(KITCHEN, "Kitchen", categories = listOf(CHAIRS)), categories = categories)
            val content = repository(FakeLaunchData(snapshotOf(menu))).content()
            assertEquals("First", content.category(CHAIRS).name)
        }

    @Test
    fun modelCatalog_categoryModelList_picturesAreCollectedFromFreshDataOnly() =
        runTest {
            val data = FakeLaunchData(snapshotOf(fresh = false))
            val repository = repository(data)
            repository.picturesInUse.test {
                expectNoEvents()
                val poster = "$HOST/api/v1/assets/9"
                val menu = defaultMenu.replace("\"name\":\"Kitchen\"", "\"name\":\"Kitchen\",\"posterUrl\":\"$poster\"")
                data.snapshot.value = snapshotOf(menu)
                assertEquals(setOf(poster), awaitItem())
            }
        }
}
