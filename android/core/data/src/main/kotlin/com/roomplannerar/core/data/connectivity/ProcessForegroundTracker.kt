package com.roomplannerar.core.data.connectivity

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Foreground flag from the process lifecycle. On return to the foreground the connection state is re-read first. */
@Singleton
class ProcessForegroundTracker
    @Inject
    constructor(
        private val connectivity: ConnectivityMonitor,
    ) : AppForegroundState {
        private val state = MutableStateFlow(false)

        override val isForeground: StateFlow<Boolean> = state.asStateFlow()

        /** Call once from `Application.onCreate` (main thread). */
        fun start() {
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) {
                        connectivity.refresh()
                        state.value = true
                    }

                    override fun onStop(owner: LifecycleOwner) {
                        state.value = false
                    }
                },
            )
        }
    }
