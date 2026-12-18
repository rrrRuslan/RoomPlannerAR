package com.roomplannerar.feature.gallery

import app.cash.turbine.test
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.testing.FakeGalleryRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class GalleryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeGalleryRepository()
    private val viewModel = GalleryViewModel(repository)

    @Test
    fun gallery_contentLoading_startsWithLoading() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
            }
        }

    @Test
    fun gallery_emptyTabState_noDesigns() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(emptyList())
                assertEquals(GalleryUiState.Empty, awaitItem())
            }
        }

    @Test
    fun gallery_contentLoading_showsSavedDesigns() =
        runTest {
            viewModel.uiState.test {
                assertEquals(GalleryUiState.Loading, awaitItem())
                repository.emit(listOf(GalleryItem("1", "Living room", Instant.EPOCH)))
                val content = awaitItem() as GalleryUiState.Content
                assertEquals(listOf(GalleryItemUi("1", "Living room")), content.items)
            }
        }

    @Test
    fun gallery_contentLoading_storageFailureShowsErrorAndRetryRecovers() =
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
}
