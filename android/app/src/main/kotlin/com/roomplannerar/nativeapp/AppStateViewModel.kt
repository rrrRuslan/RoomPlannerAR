package com.roomplannerar.nativeapp

import androidx.lifecycle.ViewModel
import com.roomplannerar.core.data.launch.LaunchSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** App-level state shared by the activity: whether the launch screens are done. */
@HiltViewModel
class AppStateViewModel
    @Inject
    constructor(
        session: LaunchSession,
    ) : ViewModel() {
        val launchCompleted: StateFlow<Boolean> = session.completed
    }
