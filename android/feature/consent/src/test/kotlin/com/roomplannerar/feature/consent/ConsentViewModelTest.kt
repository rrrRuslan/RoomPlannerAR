package com.roomplannerar.feature.consent

import app.cash.turbine.test
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ConsentViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val consent = mockk<ConsentRepository>()

    @Test
    fun analytics_consentBeforeDataCollection_userGrantsConsentOnFirstLaunch() =
        runTest {
            coEvery { consent.decide(true) } returns true
            val viewModel = ConsentViewModel(consent)
            viewModel.uiState.test {
                assertEquals(ConsentUiState(), awaitItem())
                viewModel.onAction(ConsentAction.Allow)
                assertEquals(ConsentUiState(done = true), awaitItem())
            }
            coVerify(exactly = 1) { consent.decide(true) }
        }

    @Test
    fun analytics_consentBeforeDataCollection_tapsWhileTheAnswerIsSavedAreIgnored() =
        runTest {
            val saved = CompletableDeferred<Boolean>()
            coEvery { consent.decide(any()) } coAnswers { saved.await() }
            val viewModel = ConsentViewModel(consent)
            viewModel.onAction(ConsentAction.Deny)
            viewModel.onAction(ConsentAction.Deny)
            viewModel.onAction(ConsentAction.Allow)
            saved.complete(true)
            viewModel.onAction(ConsentAction.Allow)
            coVerify(exactly = 1) { consent.decide(any()) }
        }

    @Test
    fun analytics_consentBeforeDataCollection_answerCannotBeStored() =
        runTest {
            coEvery { consent.decide(any()) } returns false
            val viewModel = ConsentViewModel(consent)
            viewModel.onAction(ConsentAction.Allow)
            assertEquals(ConsentUiState(saveFailed = true), viewModel.uiState.value)
            viewModel.onAction(ConsentAction.ContinueAfterFailure)
            assertEquals(ConsentUiState(done = true), viewModel.uiState.value)
            coVerify(exactly = 1) { consent.decide(any()) }
        }
}
