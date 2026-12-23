package com.roomplannerar.feature.gallery

import app.cash.turbine.test
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import com.roomplannerar.core.testing.FakeGalleryRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class GalleryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val repository = FakeGalleryRepository()

    // Created inside the test, after the rule has replaced Main: a view model created with the test class gets a scope
    // without a dispatcher and runs on real background threads, so the order of the states depended on timing.
    private val viewModel by lazy { GalleryViewModel(repository) }

    @Test
    fun skeleton_gallerySample_startsWithLoading() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
            }
        }

    @Test
    fun skeleton_gallerySample_emptyStorageShowsEmptyState() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(emptyList())
                assertEquals(GalleryUiState.Empty, awaitItem())
            }
        }

    @Test
    fun skeleton_gallerySample_savedDesignsShowAsContent() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH)))
                val content = awaitItem() as GalleryUiState.Content
                assertEquals(listOf(GalleryItemUi("1", "Living room")), content.items)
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
                assertEquals(GalleryUiState.Empty, awaitItem())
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
                assertEquals(content.copy(refreshFailed = true), awaitItem())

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
                assertEquals(GalleryUiState.Empty, awaitItem())

                repository.failNext()
                viewModel.onAction(GalleryAction.ScreenShown)
                assertEquals(GalleryUiState.Error, awaitItem())

                repository.emit(items)
                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
                assertEquals(1, (expectMostRecentItem() as GalleryUiState.Content).items.size)
            }
        }

    @Test
    fun gallery_contentLoading_readingAgainDoesNotShowLoading() =
        runTest {
            val items = listOf(GalleryItem("1", GalleryItemKind.Design, "Living room", Instant.EPOCH))
            listOf(items, emptyList()).forEach { stored ->
                // The second read stays unanswered, so a "Loading" state would be seen.
                val slow = mockk<GalleryRepository>()
                every { slow.observeItems(any()) } returnsMany listOf(flowOf(stored), MutableSharedFlow())
                val viewModel = GalleryViewModel(slow)
                viewModel.uiState.test {
                    skipItems(1)
                    awaitItem()

                    viewModel.onAction(GalleryAction.ScreenShown)
                    testScheduler.advanceUntilIdle()

                    expectNoEvents()
                }
                verify(exactly = 2) { slow.observeItems(any()) }
            }
        }

    @Test
    fun gallery_contentLoading_firstShowDoesNotReadTwice() =
        runTest {
            val slow = mockk<GalleryRepository>()
            every { slow.observeItems(any()) } returns MutableSharedFlow()
            val viewModel = GalleryViewModel(slow)
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())

                viewModel.onAction(GalleryAction.ScreenShown)
                testScheduler.advanceUntilIdle()
            }
            verify(exactly = 1) { slow.observeItems(any()) }
        }
}
