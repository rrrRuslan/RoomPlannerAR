package com.roomplannerar.feature.launch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.FirstLaunchStore
import com.roomplannerar.core.data.launch.InstalledVersion
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.LaterRecord
import com.roomplannerar.core.data.launch.LaunchClock
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchInputs
import com.roomplannerar.core.data.launch.LaunchSession
import com.roomplannerar.core.data.launch.LaunchStep
import com.roomplannerar.core.data.launch.LaunchSteps
import com.roomplannerar.core.data.launch.PostLaunchRouter
import com.roomplannerar.core.data.launch.UpdateLaterStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import javax.inject.Inject

/**
 * Drives the launch screens (design.md, sections 2 and 3): which step is shown comes from [LaunchSteps]; this class
 * only holds the user's choices (splash done, Continue, soft dialog answered) and runs the actions.
 * Data loading itself is [LaunchDataLoader]'s job: it started with the process, parallel to the splash.
 */
@HiltViewModel
internal class LaunchViewModel
    @Inject
    constructor(
        private val loader: LaunchDataLoader,
        private val session: LaunchSession,
        private val firstLaunchStore: FirstLaunchStore,
        private val laterStore: UpdateLaterStore,
        private val installed: InstalledVersion,
        private val router: PostLaunchRouter,
        private val retryPolicy: ManualRetryPolicy,
        private val bannerController: ConnectionBannerController,
        private val storeOpener: StoreOpener,
        private val clock: LaunchClock,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : ViewModel() {
        // The two small files are read off the main thread. Until they are read the splash is treated as the first
        // launch (no skip action, a tap does nothing) and the launch does not go on, so a tap can never skip a
        // first splash whose marker has not been read yet.
        private val firstLaunchState = MutableStateFlow(true)
        private val storesRead = MutableStateFlow(false)
        private val splashDone = MutableStateFlow(false)
        private val continued = MutableStateFlow(false)
        private val softHandled = MutableStateFlow(false)
        private val retrying = MutableStateFlow(false)
        private val later = MutableStateFlow<LaterRecord?>(null)
        private val eventChannel = Channel<LaunchEvent>(Channel.BUFFERED)
        private val forcedShown = MutableStateFlow(false)
        private var finishing = false
        private var stillOfflineJob: Job? = null

        // The collectors of the launch steps live only until the launch ends; the view model stays in the activity.
        private val observeJob = SupervisorJob(viewModelScope.coroutineContext[Job])
        private val observeScope = viewModelScope + observeJob

        val events = eventChannel.receiveAsFlow()

        // Inputs the user and the stores decide, resolved into one typed value (no positional list of flows).
        private class Choices(
            val splashDone: Boolean,
            val continued: Boolean,
            val softHandled: Boolean,
            val later: LaterRecord?,
        )

        private val choices: Flow<Choices> =
            combine(
                combine(splashDone, storesRead) { splash, read -> splash && read },
                continued,
                // A forced update lifted by a fresh configuration continues without the soft dialog (A11).
                combine(softHandled, forcedShown) { handled, forced -> handled || forced },
                later,
                ::Choices,
            )

        private val step: StateFlow<LaunchStep> =
            combine(choices, loader.attemptActive, loader.snapshot) { choices, attemptActive, snapshot ->
                LaunchSteps.resolve(
                    LaunchInputs(
                        splashDone = choices.splashDone,
                        attemptActive = attemptActive,
                        snapshot = snapshot,
                        continued = choices.continued,
                        softHandled = choices.softHandled,
                        installed = installed.version,
                        later = choices.later,
                        nowMillis = clock.currentTimeMillis(),
                    ),
                )
            }.onEach { onStep(it) }
                .stateIn(observeScope, SharingStarted.Eagerly, LaunchStep.Splash)

        val uiState: StateFlow<LaunchUiState> =
            combine(step, retrying, firstLaunchState) { step, retrying, firstLaunch ->
                when (step) {
                    LaunchStep.Splash -> LaunchUiState.Splash(firstLaunch)
                    LaunchStep.Loading -> LaunchUiState.Loading
                    LaunchStep.Offline -> LaunchUiState.Offline(retrying)
                    LaunchStep.Error -> LaunchUiState.Error
                    LaunchStep.ForcedUpdate -> LaunchUiState.ForcedUpdate
                    is LaunchStep.SoftUpdate -> LaunchUiState.SoftUpdate
                    LaunchStep.Proceed -> LaunchUiState.Finished
                }
            }.stateIn(observeScope, SharingStarted.Eagerly, LaunchUiState.Splash(firstLaunch = true))

        init {
            // No connection banner during the splash; it appears right after if the connection is still missing.
            observeScope.launch {
                step.map { it is LaunchStep.Splash }.collect { bannerController.setSuppressed(it) }
            }
            viewModelScope.launch(io) {
                firstLaunchState.value = !firstLaunchStore.isDone()
                later.value = laterStore.read()
                storesRead.value = true
            }
        }

        private fun onStep(step: LaunchStep) {
            if (step is LaunchStep.ForcedUpdate) forcedShown.value = true
            if (step is LaunchStep.Proceed && !finishing) {
                finishing = true
                viewModelScope.launch {
                    val target = router.route()
                    // The session completes only when the screen has handled the event (onFinishHandled): completing
                    // first would remove the launch screens before the event is collected and onFinished would not run.
                    eventChannel.send(LaunchEvent.Finished(target))
                    // The launch is over: stop recomputing the steps for the rest of the session.
                    bannerController.setSuppressed(false)
                    observeJob.cancel()
                }
            }
        }

        fun onAction(action: LaunchAction) {
            when (action) {
                is LaunchAction.SplashFinished -> onSplashFinished(action.fullyPlayed)
                LaunchAction.Retry -> onRetry()
                LaunchAction.Continue -> continued.value = true
                LaunchAction.Update -> onUpdate()
                LaunchAction.Later -> onLater()
            }
        }

        private fun onSplashFinished(fullyPlayed: Boolean) {
            // The first launch ends only with a complete play (an interrupted first splash counts as first again).
            if (fullyPlayed) {
                viewModelScope.launch(io) { if (!firstLaunchStore.isDone()) firstLaunchStore.markDone() }
            }
            splashDone.value = true
        }

        private fun onRetry() {
            when (retryPolicy.onManualRetry()) {
                ManualRetryDecision.StillOffline -> showStillOffline()
                ManualRetryDecision.Proceed -> viewModelScope.launch { loader.refresh() }
            }
        }

        private fun showStillOffline() {
            // A new press restarts the feedback: the earlier timer must not switch it off before its time.
            stillOfflineJob?.cancel()
            stillOfflineJob =
                viewModelScope.launch {
                    retrying.value = true
                    eventChannel.send(LaunchEvent.StillOffline)
                    delay(RETRY_FEEDBACK_MILLIS)
                    retrying.value = false
                }
        }

        private fun onUpdate() {
            if (!openStorePage(loader.snapshot.value, storeOpener)) {
                viewModelScope.launch { eventChannel.send(LaunchEvent.StoreNotOpened) }
            }
        }

        private fun onLater() {
            val recommended =
                (step.value as? LaunchStep.SoftUpdate)?.recommended ?: return
            val record = LaterRecord(recommended.normalized(), clock.currentTimeMillis())
            viewModelScope.launch(io) { laterStore.write(record) }
            later.value = record
            softHandled.value = true
        }

        /** The screen has passed the target on; the launch session is over and the navigator takes the screen. */
        fun onFinishHandled() {
            session.complete()
        }

        override fun onCleared() {
            bannerController.setSuppressed(false)
        }

        private companion object {
            const val RETRY_FEEDBACK_MILLIS = 600L
        }
    }
