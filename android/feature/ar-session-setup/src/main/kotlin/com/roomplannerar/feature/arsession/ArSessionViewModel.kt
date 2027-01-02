package com.roomplannerar.feature.arsession

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.data.catalog.CatalogDiagnostics
import com.roomplannerar.core.data.launch.BusyReason
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.feature.arsession.editor.ArEditor
import com.roomplannerar.feature.arsession.editor.EditorTipsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Holds the AR session for as long as the screen is in the back stack, so the step and the progress survive the
 * background. Nothing of the design is saved: after process death there is none to restore.
 */
@HiltViewModel
class ArSessionViewModel
    @Inject
    constructor(
        sessions: ArSessionFactory,
        busyRegistry: BusyRegistry,
        savedState: SavedStateHandle,
        tips: EditorTipsStore,
        diagnostics: CatalogDiagnostics,
    ) : ViewModel() {
        /** True when the system ended the process and navigation brought the AR screen back: it has to be left. */
        val isRestored: Boolean = savedState.contains(OPENED)

        /** For the camera view; the commands of the screen go through [onAction]. */
        val session: ArSession = sessions.open()

        /** A forced update must not cover the AR screen. */
        private val busy = busyRegistry.acquire(BusyReason.ArSession)

        val uiState: StateFlow<ArSessionState> = session.state

        /** The editor of the design, from "Ready for placement". */
        val editor = ArEditor(session, viewModelScope, diagnostics, tips)

        init {
            savedState[OPENED] = true
        }

        fun onAction(action: ArSessionAction) {
            when (action) {
                ArSessionAction.Scan -> {
                    session.scan()
                }

                ArSessionAction.Skip -> {
                    session.skip()
                }

                ArSessionAction.Ok -> {
                    session.confirm()
                }

                ArSessionAction.Restart -> {
                    session.restart()
                }

                ArSessionAction.Retry -> {
                    session.retry()
                }

                // Leaving is navigation; the session closes with the ViewModel.
                ArSessionAction.Cancel, ArSessionAction.Close -> {}
            }
        }

        override fun onCleared() {
            session.close()
            busy.release()
        }

        private companion object {
            const val OPENED = "opened"
        }
    }
