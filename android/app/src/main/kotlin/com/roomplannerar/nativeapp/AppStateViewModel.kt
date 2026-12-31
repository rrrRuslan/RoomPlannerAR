package com.roomplannerar.nativeapp

import androidx.lifecycle.ViewModel
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.data.launch.StartFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** App-level state of the activity: which part of the app is up. */
@HiltViewModel
class AppStateViewModel
    @Inject
    constructor(
        private val flow: StartFlow,
    ) : ViewModel() {
        val stage: StateFlow<PostLaunchTarget?> = flow.stage

        fun onLaunchFinished(target: PostLaunchTarget) = flow.onLaunchFinished(target)

        fun onConsentAnswered() = flow.onConsentAnswered()

        fun onNewActivity() = flow.onNewActivity()
    }
