package com.roomplannerar.feature.gallery

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import com.roomplannerar.core.testing.FakeGalleryRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant

class GalleryDeletionViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val fake = FakeGalleryRepository()
    private var deletionMillis = 0L
    private val deleted = mutableListOf<Set<String>>()
    private val repository =
        object : GalleryRepository by fake {
            override suspend fun delete(ids: Set<String>): Set<String> {
                deleted += ids
                delay(deletionMillis)
                return fake.delete(ids)
            }
        }

    private fun item(name: String) = GalleryItem(name, GalleryItemKind.Design, name, Instant.EPOCH)

    private fun deletionTest(
        block: suspend TestScope.(GalleryViewModel, ReceiveTurbine<GalleryPage>) -> Unit,
    ) = runTest {
        val checker = DeviceCapabilityChecker { DeviceCapabilityProfile(ArSupport.SUPPORTED) }
        val viewModel = GalleryViewModel(repository, { Clock.systemUTC() }, SavedStateHandle(), checker)
        viewModel.page.test {
            fake.emit(listOf("Kitchen", "Old kitchen", "Bedroom").map(::item))
            viewModel.onAction(SelectionAction.Start)
            block(viewModel, this)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun TestScope.latest(turbine: ReceiveTurbine<GalleryPage>): GalleryPage {
        advanceUntilIdle()
        return turbine.expectMostRecentItem()
    }

    private val GalleryPage.itemCount get() = (content as GalleryUiState.Content).itemCount

    @Test
    fun gallery_deleteConfirmation_deleteSelected() =
        deletionTest { viewModel, pages ->
            viewModel.onAction(SelectionAction.Toggle("Kitchen"))
            advanceUntilIdle()
            viewModel.onAction(DeletionAction.Request)
            val dialog = latest(pages).deletion.confirmation
            assertEquals(
                DeleteConfirmation(persistentSetOf("Kitchen"), DeleteScope.Selected, GalleryTab.Designs),
                dialog,
            )

            viewModel.onAction(DeletionAction.Confirm)
            viewModel.onAction(DeletionAction.Confirm)
            val after = latest(pages)

            assertEquals(listOf(setOf("Kitchen")), deleted)
            assertEquals(2, after.itemCount)
            assertNull(after.selected)
            assertEquals(DeletionState(finished = true), after.deletion)

            viewModel.onAction(DeletionAction.CounterFocused)
            assertEquals(DeletionState(), latest(pages).deletion)
        }

    @Test
    fun gallery_deleteConfirmation_cancelKeepsTheSelection() =
        deletionTest { viewModel, pages ->
            viewModel.onAction(SelectionAction.Toggle("Kitchen"))
            advanceUntilIdle()
            viewModel.onAction(DeletionAction.Request)
            viewModel.onAction(DeletionAction.Dismiss)
            val after = latest(pages)

            assertNull(after.deletion.confirmation)
            assertEquals(setOf("Kitchen"), after.selected)
            assertTrue(deleted.isEmpty())
        }

    @Test
    fun gallery_deleteConfirmation_deleteAllDuringSearchTakesOnlyTheItemsNamedWhenItOpened() =
        deletionTest { viewModel, pages ->
            viewModel.onAction(GalleryAction.SetQuery("kitchen"))
            advanceUntilIdle()
            viewModel.onAction(DeletionAction.Request)
            assertEquals(DeleteScope.Found, latest(pages).deletion.confirmation?.scope)

            fake.emit(listOf("Kitchen", "Old kitchen", "Bedroom", "New kitchen").map(::item))
            advanceUntilIdle()
            viewModel.onAction(DeletionAction.Confirm)
            advanceUntilIdle()

            assertEquals(listOf(setOf("Kitchen", "Old kitchen")), deleted)
        }

    @Test
    fun gallery_galleryUpdatesAfterDeletion_counterAfterPartialFailure() =
        deletionTest { viewModel, pages ->
            fake.failToDelete = setOf("Bedroom")
            viewModel.onAction(DeletionAction.Request)
            assertEquals(DeleteScope.All, latest(pages).deletion.confirmation?.scope)
            viewModel.onAction(DeletionAction.Confirm)
            val after = latest(pages)

            assertEquals(1, after.itemCount)
            assertEquals(DeleteFailure(1, 1, GalleryTab.Designs), after.deletion.failure)
            assertNull(after.selected)

            viewModel.onAction(DeletionAction.FailureShown)
            assertNull(latest(pages).deletion.failure)
        }

    @Test
    fun gallery_galleryUpdatesAfterDeletion_aLongDeletionBlocksTheScreen() =
        deletionTest { viewModel, pages ->
            deletionMillis = 1_000
            viewModel.onAction(DeletionAction.Request)
            advanceUntilIdle()
            viewModel.onAction(DeletionAction.Confirm)
            advanceTimeBy(299)
            runCurrent()
            assertFalse(pages.expectMostRecentItem().deletion.blocking)

            advanceTimeBy(2)
            runCurrent()
            assertTrue(pages.expectMostRecentItem().deletion.blocking)

            assertEquals(GalleryUiState.Empty(), latest(pages).content)
        }
}
