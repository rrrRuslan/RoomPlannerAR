package com.roomplannerar.feature.launch

import androidx.lifecycle.ViewModel
import com.roomplannerar.core.data.launch.ForcedUpdateMonitor
import com.roomplannerar.core.data.launch.LaunchDataLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject

@HiltViewModel
internal class ForcedUpdateViewModel
    @Inject
    constructor(
        monitor: ForcedUpdateMonitor,
        private val loader: LaunchDataLoader,
        private val storeOpener: StoreOpener,
    ) : ViewModel() {
        val blocking: StateFlow<Boolean> = monitor.blocking

        private val eventChannel = Channel<Unit>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        fun onUpdate() {
            if (!openStorePage(loader.snapshot.value, storeOpener)) eventChannel.trySend(Unit)
        }
    }
