package com.roomplannerar.nativeapp

import androidx.lifecycle.ViewModel
import com.roomplannerar.core.data.connectivity.ConnectionBanner
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ConnectionBannerViewModel
    @Inject
    constructor(
        controller: ConnectionBannerController,
    ) : ViewModel() {
        val banner: StateFlow<ConnectionBanner> = controller.banner
    }
