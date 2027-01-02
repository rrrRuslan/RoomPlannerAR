package com.roomplannerar.feature.arsession

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.test
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.testing.MainDispatcherRule
import com.roomplannerar.feature.arsession.editor.tipsStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ArSessionViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val session = FakeArSession()
    private var opened = 0
    private val busy = BusyRegistry()
    private val store = ViewModelStore()

    private val savedState = SavedStateHandle()

    private fun viewModel(): ArSessionViewModel {
        val sessions =
            ArSessionFactory {
                opened++
                session
            }
        val create = { ArSessionViewModel(sessions, busy, savedState, tipsStore()) {} }
        val factory = viewModelFactory { initializer { create() } }
        return ViewModelProvider.create(store, factory)[ArSessionViewModel::class]
    }

    private fun startPosition() = SceneSetupState.StartPosition(actionsEnabled = true)

    @Test
    fun arSessionSetup_arSessionStartStates_startingThenRunning() =
        runTest {
            val model = viewModel()

            model.uiState.test {
                assertEquals(ArSessionState.Starting, awaitItem())
                session.emit(startPosition())
                assertEquals(ArSessionState.Running(ArTracking.NORMAL, startPosition()), awaitItem())
            }
            viewModel()
            assertEquals(1, opened)
        }

    @Test
    fun arSessionSetup_backgroundingAndReturningToTheArSession_restoredProcessIsMarked() {
        assertFalse(viewModel().isRestored)
        store.clear()

        // The same saved state with a new ViewModel: only the process death leaves it.
        assertTrue(viewModel().isRestored)
    }

    @Test
    fun arSessionSetup_surroundingsScanProgress_commandsReachTheSession() {
        val model = viewModel()
        session.emit(startPosition())

        model.onAction(ArSessionAction.Scan)
        session.emit(SceneSetupState.Completed)
        model.onAction(ArSessionAction.Ok)
        session.emit(startPosition())
        model.onAction(ArSessionAction.Skip)
        model.onAction(ArSessionAction.Restart)

        assertEquals(listOf("scan", "confirm", "skip", "restart"), session.commands)
    }

    @Test
    fun arSessionSetup_arSessionFailure_retryStartsAgain() {
        val model = viewModel()
        session.emit(ArSessionState.Failed(ArSessionError.RUNTIME_FAILED))

        model.onAction(ArSessionAction.Retry)

        assertEquals(ArSessionState.Starting, model.uiState.value)
    }

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_closesTheSessionWithTheScreen() {
        val model = viewModel()
        assertTrue(busy.isBusy.value)
        model.onAction(ArSessionAction.Cancel)
        assertFalse(session.isClosed)

        store.clear()

        assertTrue(session.isClosed)
        assertFalse(busy.isBusy.value)
    }
}
