package com.roomplannerar.feature.roomscan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.roomplannerar.core.ar.scan.RoomScanFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Why the screen is over. */
sealed interface ScanExit {
    data object Discarded : ScanExit

    data class Saved(
        val scanId: String,
    ) : ScanExit
}

@HiltViewModel
class RoomScanViewModel
    @Inject
    constructor(
        scans: RoomScanFactory,
        saver: ScanSaver,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val _exit = MutableStateFlow<ScanExit?>(null)
        val exit: StateFlow<ScanExit?> = _exit.asStateFlow()
    }
