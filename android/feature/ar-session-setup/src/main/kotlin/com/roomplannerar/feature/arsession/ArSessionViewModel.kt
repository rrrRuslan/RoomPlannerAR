package com.roomplannerar.feature.arsession

import androidx.lifecycle.ViewModel
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.data.launch.BusyReason
import com.roomplannerar.core.data.launch.BusyRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Holds the AR session for as long as the screen is in the back stack, so the step and the progress survive the
 * background. Nothing is saved: after process death there is no design to restore.
 */
@HiltViewModel
class ArSessionViewModel
    @Inject
    constructor(
        sessions: ArSessionFactory,
        busyRegistry: BusyRegistry,
    ) : ViewModel() {
        private val session = sessions.open()

        /** A forced update must not cover the AR screen. */
        private val busy = busyRegistry.acquire(BusyReason.ArSession)

        val uiState: StateFlow<ArSessionState> = session.state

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
    }
