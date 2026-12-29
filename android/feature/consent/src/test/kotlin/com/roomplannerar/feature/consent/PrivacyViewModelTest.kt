package com.roomplannerar.feature.consent

import app.cash.turbine.test
import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRecord
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PrivacyViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val consent = mockk<ConsentRepository>()

    private fun viewModel(decision: ConsentDecision): PrivacyViewModel {
        every { consent.current() } returns ConsentRecord(decision)
        return PrivacyViewModel(consent)
    }

    @Test
    fun analytics_consentCanBeChangedLater_theSwitchShowsTheSavedDecision() {
        assertEquals(PrivacyUiState(on = true), viewModel(ConsentDecision.Granted).uiState.value)
        assertEquals(PrivacyUiState(on = false), viewModel(ConsentDecision.Denied).uiState.value)
        assertEquals(PrivacyUiState(on = false), viewModel(ConsentDecision.Unanswered).uiState.value)
    }

    @Test
    fun analytics_consentCanBeChangedLater_userRevokesConsent() =
        runTest {
            val saved = CompletableDeferred<Boolean>()
            coEvery { consent.decide(false) } coAnswers { saved.await() }
            val viewModel = viewModel(ConsentDecision.Granted)
            viewModel.uiState.test {
                assertEquals(PrivacyUiState(on = true), awaitItem())
                viewModel.onAction(PrivacyAction.Switch(false))
                // The new position at once; further taps are ignored while it is saved.
                assertEquals(PrivacyUiState(on = false), awaitItem())
                viewModel.onAction(PrivacyAction.Switch(true))
                saved.complete(true)
                expectNoEvents()
            }
            coVerify(exactly = 1) { consent.decide(any()) }
        }

    @Test
    fun analytics_consentCanBeChangedLater_userGrantsConsentAfterDeclining() {
        coEvery { consent.decide(true) } returns true
        val viewModel = viewModel(ConsentDecision.Denied)
        viewModel.onAction(PrivacyAction.Switch(true))
        assertEquals(PrivacyUiState(on = true), viewModel.uiState.value)
        coVerify(exactly = 1) { consent.decide(true) }
    }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStored() {
        coEvery { consent.decide(any()) } returns false
        val on = viewModel(ConsentDecision.Granted)
        on.onAction(PrivacyAction.Switch(false))
        assertEquals(PrivacyUiState(on = true, failure = PrivacyFailure.StillOn), on.uiState.value)
        on.onAction(PrivacyAction.FailureShown)
        assertEquals(PrivacyUiState(on = true), on.uiState.value)

        val unknown = viewModel(ConsentDecision.Unanswered)
        unknown.onAction(PrivacyAction.Switch(true))
        assertEquals(PrivacyUiState(on = false, failure = PrivacyFailure.StillOff), unknown.uiState.value)
        // The same switch tries again.
        unknown.onAction(PrivacyAction.Switch(true))
        coVerify(exactly = 2) { consent.decide(true) }
    }
}
