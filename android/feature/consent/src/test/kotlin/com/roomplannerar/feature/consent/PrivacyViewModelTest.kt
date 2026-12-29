package com.roomplannerar.feature.consent

import app.cash.turbine.test
import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRecord
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PrivacyViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private fun TestScope.viewModel(store: FakeConsentStore) = PrivacyViewModel(consentRepository(store))

    private fun stored(
        decision: ConsentDecision,
        fails: Boolean = false,
    ) = FakeConsentStore(ConsentRecord(decision)).also { it.fails = fails }

    @Test
    fun analytics_consentCanBeChangedLater_theSwitchShowsTheSavedDecision() =
        runTest(mainDispatcher.dispatcher) {
            assertEquals(PrivacyUiState(on = true), viewModel(stored(ConsentDecision.Granted)).uiState.value)
            assertEquals(PrivacyUiState(on = false), viewModel(stored(ConsentDecision.Denied)).uiState.value)
            assertEquals(PrivacyUiState(on = false), viewModel(stored(ConsentDecision.Unanswered)).uiState.value)
        }

    @Test
    fun analytics_consentCanBeChangedLater_userRevokesConsent() =
        runTest(mainDispatcher.dispatcher) {
            val store = stored(ConsentDecision.Granted)
            val viewModel = viewModel(store)
            viewModel.uiState.test {
                assertEquals(PrivacyUiState(on = true), awaitItem())
                viewModel.onAction(PrivacyAction.Switch(false))
                // The new position at once; further taps are ignored while it is saved.
                assertEquals(PrivacyUiState(on = false), awaitItem())
                viewModel.onAction(PrivacyAction.Switch(true))
                advanceUntilIdle()
                expectNoEvents()
            }
            assertEquals(ConsentDecision.Denied, store.record.decision)
        }

    @Test
    fun analytics_consentCanBeChangedLater_userGrantsConsentAfterDeclining() =
        runTest(mainDispatcher.dispatcher) {
            val store = stored(ConsentDecision.Denied)
            val viewModel = viewModel(store)
            viewModel.onAction(PrivacyAction.Switch(true))
            advanceUntilIdle()
            assertEquals(PrivacyUiState(on = true), viewModel.uiState.value)
            assertEquals(ConsentDecision.Granted, store.record.decision)
        }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStored() =
        runTest(mainDispatcher.dispatcher) {
            val on = viewModel(stored(ConsentDecision.Granted, fails = true))
            on.onAction(PrivacyAction.Switch(false))
            advanceUntilIdle()
            assertEquals(PrivacyUiState(on = true, failure = PrivacyFailure.StillOn), on.uiState.value)
            on.onAction(PrivacyAction.FailureShown)
            assertEquals(PrivacyUiState(on = true), on.uiState.value)

            val store = stored(ConsentDecision.Unanswered, fails = true)
            val unknown = viewModel(store)
            unknown.onAction(PrivacyAction.Switch(true))
            advanceUntilIdle()
            assertEquals(PrivacyUiState(on = false, failure = PrivacyFailure.StillOff), unknown.uiState.value)
            // The same switch tries again.
            store.fails = false
            unknown.onAction(PrivacyAction.Switch(true))
            advanceUntilIdle()
            assertEquals(PrivacyUiState(on = true), unknown.uiState.value)
        }

    @Test
    fun analytics_consentCanBeChangedLater_reopenedWhileTheChoiceIsSaved() =
        runTest(mainDispatcher.dispatcher) {
            val store = FakeConsentStore(ConsentRecord(ConsentDecision.Granted))
            val repository = consentRepository(store)
            PrivacyViewModel(repository).onAction(PrivacyAction.Switch(false))
            val reopened = PrivacyViewModel(repository)
            assertEquals(PrivacyUiState(on = false), reopened.uiState.value)
            advanceUntilIdle()
            assertEquals(PrivacyUiState(on = false), reopened.uiState.value)
        }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStoredAfterTheScreenIsLeft() =
        runTest(mainDispatcher.dispatcher) {
            val store = FakeConsentStore(ConsentRecord(ConsentDecision.Granted)).apply { fails = true }
            val repository = consentRepository(store)
            PrivacyViewModel(repository).onAction(PrivacyAction.Switch(false))
            val during = PrivacyViewModel(repository)
            advanceUntilIdle()
            val failed = PrivacyUiState(on = true, failure = PrivacyFailure.StillOn)
            assertEquals(failed, during.uiState.value)
            assertEquals(failed, PrivacyViewModel(repository).uiState.value)
            // Said once.
            during.onAction(PrivacyAction.FailureShown)
            assertEquals(PrivacyUiState(on = true), PrivacyViewModel(repository).uiState.value)
        }
}
