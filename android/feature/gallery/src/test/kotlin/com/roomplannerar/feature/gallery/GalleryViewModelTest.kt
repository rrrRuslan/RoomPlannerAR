package com.roomplannerar.feature.gallery

import app.cash.turbine.test
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import com.roomplannerar.core.testing.FakeGalleryRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

    // Created inside the test, after the rule has replaced Main: a view model created with the test class gets a scope
    // without a dispatcher and runs on real background threads, so the order of the states depended on timing.
    private val viewModel by lazy { GalleryViewModel(repository, { clock }) }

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
                val viewModel = GalleryViewModel(slow, { clock })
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
            val viewModel = GalleryViewModel(slow, { clock })
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())

                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
            }
            assertEquals(1, slow.reads)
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

/** Answers the n-th read with the n-th flow (the last one repeats) and counts the reads. */
private class ScriptedRepository(
    private vararg val answers: Flow<List<GalleryItem>>,
) : GalleryRepository {
    var reads = 0
        private set

    override fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>> =
        answers[minOf(reads++, answers.lastIndex)]

    override suspend fun delete(ids: Set<String>): Set<String> = emptySet()
}
