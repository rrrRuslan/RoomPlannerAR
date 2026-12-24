package com.roomplannerar.feature.arentry

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesInstaller
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.model.GalleryItemKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The steps between a create action and the AR screen: device check, AR services, camera, profile again, warning. A
 * step whose condition is met is skipped, and nothing is remembered between two actions.
 *
 * One small handler per action of one state machine; splitting it would hide the order of the steps.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class ArEntryViewModel
    @Inject
    constructor(
        private val capabilities: DeviceCapabilityChecker,
        private val installer: ArServicesInstaller,
        private val camera: CameraPermission,
        @LowerAccuracyAcknowledged private val acknowledged: LocalFlag,
    ) : ViewModel() {
        private val state = MutableStateFlow<ArEntryUiState>(ArEntryUiState.Idle)
        val uiState: StateFlow<ArEntryUiState> = state.asStateFlow()

        private val effectChannel = Channel<ArEntryEffect>(Channel.BUFFERED)
        val effects: Flow<ArEntryEffect> = effectChannel.receiveAsFlow()

        private var kind = GalleryItemKind.Design
        private var check: Job? = null
        private var requesting = false
        private var opening = false
        private var installStarted = false

        /** The installation of this action said it was done: services that are still missing are an error. */
        private var installed = false

        fun onAction(action: ArEntryAction) {
            when (action) {
                is ArEntryAction.Start -> start(action.kind)
                ArEntryAction.Retry -> retry()
                ArEntryAction.Continue -> requestCamera()
                is ArEntryAction.CameraRead -> onCameraRead(action.facts)
                is ArEntryAction.CameraResult -> onCameraResult(action.facts, action.answerMillis)
                ArEntryAction.OpenSettings -> openSettings()
                ArEntryAction.SettingsNotOpened -> state.value = ArEntryUiState.Camera(CameraDialog.SettingsNotOpened)
                ArEntryAction.GotIt -> acknowledge()
                ArEntryAction.Cancel -> cancel()
                ArEntryAction.Shown -> shown()
            }
        }

        private fun start(chosen: GalleryItemKind) {
            if (state.value != ArEntryUiState.Idle) return
            kind = chosen
            installed = false
            state.value = ArEntryUiState.Busy
            checkDevice()
        }

        private fun retry() {
            val blocked = state.value as? ArEntryUiState.Blocked ?: return
            if (blocked.retrying || blocked.reason == ArBlock.Unsupported) return
            state.value = blocked.copy(retrying = true)
            installed = false
            checkDevice()
        }

        private fun checkDevice() {
            whenReady {
                state.value = ArEntryUiState.Busy
                send(ArEntryEffect.ReadCamera)
            }
        }

        /** Re-reads the profile; [next] runs only when an AR session can start. */
        private fun whenReady(next: (DeviceCapabilityProfile) -> Unit) {
            check =
                viewModelScope.launch {
                    var profile = capabilities.check()
                    // One automatic retry before the error state.
                    if (profile.arSupport == ArSupport.UNDETERMINED_ERROR) profile = capabilities.check()
                    val block =
                        when (profile.arSupport) {
                            ArSupport.UNSUPPORTED -> ArBlock.Unsupported
                            ArSupport.UNDETERMINED_OFFLINE -> ArBlock.Offline
                            ArSupport.UNDETERMINED_ERROR -> ArBlock.CheckFailed
                            ArSupport.SUPPORTED -> null
                        }
                    when {
                        block != null -> state.value = ArEntryUiState.Blocked(block)
                        profile.arServices == ArServicesState.READY -> next(profile)
                        profile.arServices == ArServicesState.UNKNOWN -> block(ArBlock.CheckFailed)
                        installed -> block(ArBlock.ServicesFailed)
                        else -> startInstall()
                    }
                }
        }

        private fun block(reason: ArBlock) {
            state.value = ArEntryUiState.Blocked(reason)
        }

        /** The screen runs [installServices]; after "Retry" its blocking screen stays behind the system windows. */
        private fun startInstall() {
            installStarted = false
            val retried = (state.value as? ArEntryUiState.Blocked)?.reason
            state.value = ArEntryUiState.Installing(retried)
        }

        /**
         * Called by the screen while the state is [ArEntryUiState.Installing], on the main thread and in a scope that
         * ends with [activity], which is not kept. A second call for one installation means that the first one ended
         * with its activity: nothing is started again, only the profile tells how it went.
         */
        suspend fun installServices(activity: Activity) {
            if (state.value !is ArEntryUiState.Installing) return
            if (installStarted) {
                val services = capabilities.check().arServices
                onInstalled(
                    if (services == ArServicesState.READY) {
                        ArServicesInstallResult.READY
                    } else {
                        ArServicesInstallResult.DECLINED
                    },
                )
            } else {
                installStarted = true
                onInstalled(installer.install(activity))
            }
        }

        private fun onInstalled(result: ArServicesInstallResult) {
            if (state.value !is ArEntryUiState.Installing) return
            when (result) {
                ArServicesInstallResult.READY -> {
                    installed = true
                    state.value = ArEntryUiState.Busy
                    checkDevice()
                }

                ArServicesInstallResult.DECLINED -> {
                    state.value = ArEntryUiState.ServicesDeclined
                }

                ArServicesInstallResult.FAILED -> {
                    block(ArBlock.ServicesFailed)
                }

                ArServicesInstallResult.OFFLINE -> {
                    block(ArBlock.ServicesOffline)
                }
            }
        }

        private fun onCameraRead(facts: CameraFacts) {
            if (state.value != ArEntryUiState.Busy) return
            when (camera.status(facts)) {
                CameraStatus.Granted -> afterCamera()
                CameraStatus.Requestable -> state.value = ArEntryUiState.CameraExplanation
                CameraStatus.NeedsSettings -> state.value = ArEntryUiState.Camera(CameraDialog.Settings)
                CameraStatus.BlockedByPolicy -> state.value = ArEntryUiState.Camera(CameraDialog.BlockedByPolicy)
            }
        }

        private fun requestCamera() {
            if (state.value != ArEntryUiState.CameraExplanation || requesting) return
            requesting = true
            send(ArEntryEffect.RequestCamera)
        }

        private fun onCameraResult(
            facts: CameraFacts,
            answerMillis: Long,
        ) {
            requesting = false
            // Also when the action is gone: a first denial has to be seen.
            val status = camera.status(facts)
            if (state.value != ArEntryUiState.CameraExplanation) return
            when (status) {
                CameraStatus.Granted -> {
                    afterCamera()
                }

                CameraStatus.BlockedByPolicy -> {
                    state.value = ArEntryUiState.Camera(CameraDialog.BlockedByPolicy)
                }

                // A denial cancels quietly. A request that was never shown is not a denial: Settings is the way.
                CameraStatus.Requestable, CameraStatus.NeedsSettings -> {
                    if (camera.onlySettingsHelp(facts, answerMillis)) {
                        state.value = ArEntryUiState.Camera(CameraDialog.Settings)
                    } else {
                        state.value = ArEntryUiState.Idle
                    }
                }
            }
        }

        /** The depth support is known only now, with the camera granted. */
        private fun afterCamera() {
            state.value = ArEntryUiState.Busy
            whenReady { profile ->
                if (profile.depth == DepthSupport.UNSUPPORTED && !acknowledged.isSet()) {
                    state.value = ArEntryUiState.LowerAccuracyWarning
                } else {
                    open()
                }
            }
        }

        private fun acknowledge() {
            if (state.value != ArEntryUiState.LowerAccuracyWarning) return
            acknowledged.set(true)
            open()
        }

        private fun open() {
            opening = true
            state.value = ArEntryUiState.Opening
            send(ArEntryEffect.OpenAr(kind))
        }

        private fun openSettings() {
            if (state.value != ArEntryUiState.Camera(CameraDialog.Settings)) return
            // The action does not continue after Settings.
            camera.forgetDenial()
            state.value = ArEntryUiState.Idle
            send(ArEntryEffect.OpenSettings)
        }

        private fun cancel() {
            // Too late once the AR screen is on its way.
            if (state.value == ArEntryUiState.Opening) return
            check?.cancel()
            state.value = ArEntryUiState.Idle
        }

        /** Also after a system window over the app, so only an opened AR screen ends the action here. */
        private fun shown() {
            if (!opening) return
            opening = false
            state.value = ArEntryUiState.Idle
        }

        private fun send(effect: ArEntryEffect) {
            effectChannel.trySend(effect)
        }
    }
