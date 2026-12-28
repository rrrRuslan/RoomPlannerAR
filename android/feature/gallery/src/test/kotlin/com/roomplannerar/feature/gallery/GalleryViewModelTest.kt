package com.roomplannerar.feature.gallery

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.cash.turbine.turbineScope
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import com.roomplannerar.core.testing.FakeGalleryRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class GalleryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val repository = FakeGalleryRepository()
    private var clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
    private var capabilities = DeviceCapabilityChecker { DeviceCapabilityProfile(ArSupport.SUPPORTED) }

    // Created inside the test, after the rule has replaced Main: a view model created with the test class gets a scope
    // without a dispatcher and runs on real background threads, so the order of the states depended on timing.
    private val viewModel by lazy { GalleryViewModel(repository, { clock }, SavedStateHandle(), capabilities) }

    @Test
    fun gallery_contentLoading_startsWithLoading() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
            }
        }

    @Test
    fun gallery_emptyTabState_emptyStorage() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(emptyList())
                assertEquals(GalleryUiState.Empty(), awaitItem())
            }
        }

    @Test
    fun gallery_contentLoading_savedDesignsShowAsContent() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH)))
                val content = awaitItem() as GalleryUiState.Content
                assertEquals(listOf(GalleryItemUi("1", "Living room", Instant.EPOCH)), content.sections.single().items)
            }
        }

    @Test
    fun gallery_contentLoading_storageFailureBeforeContentShowsErrorAndRetryRecovers() =
        runTest {
            repository.failNext()
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                assertEquals(GalleryUiState.Error, awaitItem())

                repository.emit(emptyList())
                viewModel.onAction(GalleryAction.Retry)
                assertEquals(GalleryUiState.Loading, awaitItem())
                assertEquals(GalleryUiState.Empty(), awaitItem())
            }
        }

    @Test
    fun gallery_contentLoading_refreshFailsAfterContentWasShown() =
        runTest {
            val items = listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH))
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(items)
                val content = awaitItem() as GalleryUiState.Content

                repository.emitError()
                assertEquals(content.copy(refreshFailure = 1), awaitItem())

                viewModel.onAction(GalleryAction.RefreshErrorDismissed)
                assertEquals(content, awaitItem())
                viewModel.onAction(GalleryAction.Retry)
                assertEquals(content.copy(refreshFailure = 2), awaitItem()) // the retry failed too

                repository.emit(items)
                viewModel.onAction(GalleryAction.Retry)
                assertEquals(content, awaitItem())
            }
        }

    @Test
    fun gallery_contentLoading_readsAgainWhenTheScreenIsShown() =
        runTest {
            val items = listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH))
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(emptyList())
                assertEquals(GalleryUiState.Empty(), awaitItem())

                repository.failNext()
                viewModel.onAction(GalleryAction.ScreenShown)
                assertEquals(GalleryUiState.Empty(refreshFailure = 1), awaitItem())

                repository.emit(items)
                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
                assertEquals(1, (expectMostRecentItem() as GalleryUiState.Content).itemCount)
            }
        }

    @Test
    fun gallery_contentLoading_readingAgainDoesNotShowLoading() =
        runTest {
            val items = listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH))
            listOf(items, emptyList()).forEach { stored ->
                // The second read stays unanswered, so a "Loading" state would be seen.
                val slow = ScriptedRepository(flowOf(stored), MutableSharedFlow())
                val viewModel = GalleryViewModel(slow, { clock }, SavedStateHandle(), capabilities)
                viewModel.uiState.test {
                    skipItems(1)
                    awaitItem()

                    viewModel.onAction(GalleryAction.ScreenShown)
                    testScheduler.advanceUntilIdle()

                    expectNoEvents()
                }
                assertEquals(2, slow.reads)
            }
        }

    @Test
    fun gallery_contentLoading_firstShowDoesNotReadTwice() =
        runTest {
            val slow = ScriptedRepository(MutableSharedFlow())
            val viewModel = GalleryViewModel(slow, { clock }, SavedStateHandle(), capabilities)
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())

                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
            }
            assertEquals(1, slow.reads)
        }

    @Test
    fun gallery_designsAndScansTabs_everyTabShowsItsOwnItems() =
        runTest {
            val scan = GalleryItem("2", GalleryItemKind.Scan, "Hall", Instant.EPOCH)
            viewModel.page.test {
                assertEquals(GalleryPage(checkingAr = true), awaitItem())
                repository.emit(listOf(scan))
                assertEquals(
                    GalleryPage(GalleryTab.Designs, GalleryUiState.Empty()),
                    run {
                        testScheduler.advanceUntilIdle()
                        expectMostRecentItem()
                    },
                )

                viewModel.onAction(GalleryAction.SelectTab(GalleryTab.Scans))

                val page =
                    run {
                        testScheduler.advanceUntilIdle()
                        expectMostRecentItem()
                    }
                assertEquals(GalleryTab.Scans, page.tab)
                assertEquals(1, (page.content as GalleryUiState.Content).itemCount)
            }
        }

    @Test
    fun gallery_createActionsOnTheMainScreen_onlyOneLaunchUntilTheScreenIsShownAgain() =
        runTest {
            turbineScope {
                val page = viewModel.page.testIn(backgroundScope)
                val screens = viewModel.openScreen.testIn(backgroundScope)
                repository.emit(emptyList())
                testScheduler.advanceUntilIdle()
                assertFalse(page.expectMostRecentItem().launching)

                viewModel.onAction(GalleryAction.Open)
                viewModel.onAction(GalleryAction.Open)
                viewModel.onAction(GalleryAction.OpenGuide)
                testScheduler.advanceUntilIdle()
                assertTrue(page.expectMostRecentItem().launching)
                screens.awaitItem()
                screens.expectNoEvents()

                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
                assertFalse(page.expectMostRecentItem().launching)
                viewModel.onAction(GalleryAction.Open)
                screens.awaitItem()
            }
        }

    @Test
    fun gallery_galleryMainScreen_guideOpensOnceWithoutTheStartingState() =
        runTest {
            viewModel.page.test {
                repository.emit(emptyList())
                turbineScope {
                    val screens = viewModel.openScreen.testIn(backgroundScope)
                    val guides = viewModel.openGuide.testIn(backgroundScope)
                    viewModel.onAction(GalleryAction.OpenGuide)
                    viewModel.onAction(GalleryAction.OpenGuide)
                    viewModel.onAction(GalleryAction.Open)
                    guides.awaitItem()
                    guides.expectNoEvents()
                    screens.expectNoEvents()
                    guides.cancel()
                    screens.cancel()
                }
                testScheduler.advanceUntilIdle()
                assertFalse(expectMostRecentItem().launching)
            }
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_checkIsStillInProgress() =
        runTest {
            val unanswered = CompletableDeferred<DeviceCapabilityProfile>()
            capabilities = DeviceCapabilityChecker { unanswered.await() }
            viewModel.page.test {
                skipItems(1)
                repository.emit(listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH)))
                val checking = awaitItem()
                assertTrue(checking.checkingAr)
                assertTrue(checking.content is GalleryUiState.Content) // saved items are shown meanwhile

                unanswered.complete(DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR))

                assertFalse(awaitItem().checkingAr)
            }
        }

    @Test
    fun gallery_listAndGridViews_oneChoiceForBothTabs() =
        runTest {
            viewModel.page.test {
                skipItems(1)
                repository.emit(emptyList())
                viewModel.onAction(GalleryAction.ToggleView)
                viewModel.onAction(GalleryAction.SelectTab(GalleryTab.Scans))
                testScheduler.advanceUntilIdle()

                assertTrue(expectMostRecentItem().grid)
            }
        }

    @Test
    fun gallery_searchByName_queryIsKeptAcrossTabsAndAnEmptyTabStaysEmpty() =
        runTest {
            fun item(
                id: String,
                name: String,
            ) = GalleryItem(id, GalleryItemKind.Design, name, Instant.EPOCH)
            viewModel.page.test {
                repository.emit(listOf(item("1", "Kitchen"), item("2", "Old kitchen"), item("3", "Bedroom")))
                viewModel.onAction(GalleryAction.SetQuery("KITCH"))
                testScheduler.advanceUntilIdle()
                val found = expectMostRecentItem().content as GalleryUiState.Content
                assertEquals(2 to 3, found.matched to found.itemCount)

                viewModel.onAction(GalleryAction.SetQuery("garage"))
                testScheduler.advanceUntilIdle()
                val none = expectMostRecentItem().content as GalleryUiState.Content
                assertEquals(0 to 0, none.matched to none.sections.size)

                viewModel.onAction(GalleryAction.SelectTab(GalleryTab.Scans))
                testScheduler.advanceUntilIdle()
                assertEquals(GalleryUiState.Empty(), expectMostRecentItem().content)
                assertEquals("garage", viewModel.savedQuery)
            }
        }

    @Test
    fun gallery_selectionMode_onlyFoundItemsStaySelectedAndDoneDropsTheChoice() =
        runTest {
            viewModel.page.test {
                val items =
                    listOf(
                        "Kitchen",
                        "Bedroom",
                    ).map { GalleryItem(it, GalleryItemKind.Design, it, Instant.EPOCH) }
                repository.emit(items)
                viewModel.onAction(SelectionAction.Start)
                viewModel.onAction(SelectionAction.Toggle("Kitchen"))
                viewModel.onAction(SelectionAction.Toggle("Bedroom"))
                testScheduler.advanceUntilIdle()
                assertEquals(setOf("Kitchen", "Bedroom"), expectMostRecentItem().selected)

                viewModel.onAction(GalleryAction.SetQuery("kitch"))
                testScheduler.advanceUntilIdle()
                assertEquals(setOf("Kitchen"), expectMostRecentItem().selected)

                viewModel.onAction(SelectionAction.End)
                testScheduler.advanceUntilIdle()
                assertEquals(null, expectMostRecentItem().selected)
            }
        }

    @Test
    fun gallery_contentLoading_aNewFailureAfterASuccessfulReadIsShownAgain() =
        runTest {
            val items = listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH))
            viewModel.page.test {
                suspend fun failureAfter(event: suspend () -> Unit): Int? {
                    event()
                    testScheduler.advanceUntilIdle()
                    return (viewModel.page.value.content as GalleryUiState.Loaded).refreshFailure
                }
                repository.emit(items)
                testScheduler.advanceUntilIdle()

                val first = failureAfter { repository.emitError() }
                assertNull(failureAfter { viewModel.onAction(GalleryAction.RefreshErrorDismissed) })
                assertNull(
                    failureAfter {
                        repository.emit(items)
                        viewModel.onAction(GalleryAction.ScreenShown)
                    },
                )
                val second = failureAfter { repository.emitError() }

                assertEquals(1 to 2, first to second)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun gallery_groupingByDate_groupsFollowTheDayWhenTheScreenIsShownAgain() =
        runTest {
            viewModel.uiState.test {
                skipItems(1)
                repository.emit(listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH)))
                assertEquals(DateGroup.Previous7Days, (awaitItem() as GalleryUiState.Content).sections.single().group)

                clock = Clock.offset(clock, Duration.ofDays(8))
                viewModel.onAction(GalleryAction.ScreenShown)

                assertEquals(DateGroup.Previous30Days, (awaitItem() as GalleryUiState.Content).sections.single().group)
            }
        }
}

/** The state of the selected tab. */
private val GalleryViewModel.uiState get() = page.map { it.content }.distinctUntilChanged()

/** Answers the n-th read with the n-th flow (the last one repeats) and counts the reads. */
private class ScriptedRepository(
    private vararg val answers: Flow<List<GalleryItem>>,
) : GalleryRepository {
    var reads = 0
        private set

    /** Only the reads of designs are scripted and counted; there are no scans. */
    override fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>> =
        if (kind == GalleryItemKind.Scan) flowOf(emptyList()) else answers[minOf(reads++, answers.lastIndex)]

    override suspend fun delete(ids: Set<String>): Set<String> = emptySet()
}
