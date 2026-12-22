package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Retries loads that failed because the device was offline, once per connection restore (openspec `connectivity`,
 * "Failed loads are retried after the connection is restored").
 *
 * Usage: a loader that failed *because of missing connection* calls [markFailed] with a stable [key] of the data
 * (not of the screen), so several screens waiting for the same data cause a single request. The `retry` lambda must
 * reload the data and publish the result (success or its own error state); when it throws, the load is dropped and
 * is NOT retried again until the next restore or a user action (no loops). Loads that succeed call [markSucceeded].
 * Downloads started by the user must not be registered here.
 *
 * The coordinator outlives screens: `retry` must call a repository and must not capture a ViewModel or other UI
 * state. A load that is no longer needed is dropped with [cancel].
 */
@Singleton
class ReconnectRetryCoordinator
    @Inject
    constructor(
        connectivity: ConnectivityMonitor,
        foreground: AppForegroundState,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val lock = Any()
        private val pending = LinkedHashMap<String, suspend () -> Unit>()
        private val inFlight = HashMap<String, Job>()

        // Counts offline -> online transitions. A key gets at most one attempt per epoch (no loops).
        private val attemptedEpoch = HashMap<String, Int>()
        private var epoch = 0
        private var online = connectivity.isOnline.value
        private var foreground = foreground.isForeground.value

        init {
            scope.launch {
                combine(connectivity.isOnline, foreground.isForeground) { online, fg -> online to fg }
                    .collect { (online, fg) -> onState(online, fg) }
            }
        }

        /**
         * Registers a load that failed because of missing connection. If the connection has already come back
         * (it returned while the request was failing), the one attempt of this restore starts at once.
         */
        fun markFailed(
            key: String,
            retry: suspend () -> Unit,
        ) {
            synchronized(lock) { pending[key] = retry }
            runDue()
        }

        fun markSucceeded(key: String) {
            synchronized(lock) {
                pending.remove(key)
                attemptedEpoch.remove(key)
            }
        }

        /** Forgets a registered load, for example when nothing needs its data any more. A running attempt continues. */
        fun cancel(key: String) {
            synchronized(lock) { pending.remove(key) }
        }

        private fun onState(
            online: Boolean,
            foreground: Boolean,
        ) {
            synchronized(lock) {
                if (online && !this.online) epoch++
                this.online = online
                this.foreground = foreground
            }
            runDue()
        }

        private fun runDue() {
            val due =
                synchronized(lock) {
                    if (!(online && foreground && epoch > 0)) return
                    val result = mutableListOf<Pair<String, suspend () -> Unit>>()
                    val iterator = pending.iterator()
                    while (iterator.hasNext()) {
                        val (key, retry) = iterator.next()
                        // A key whose previous attempt still runs stays pending; re-checked when that attempt ends.
                        if (attemptedEpoch[key] != epoch && inFlight[key]?.isActive != true) {
                            attemptedEpoch[key] = epoch
                            result += key to retry
                            iterator.remove()
                        }
                    }
                    result
                }
            due.forEach { (key, retry) -> launchRetry(key, retry) }
        }

        private fun launchRetry(
            key: String,
            retry: suspend () -> Unit,
        ) {
            val job =
                scope.launch {
                    try {
                        retry()
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (
                        @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,
                    ) {
                        // The loader reports its own error state; no automatic second attempt.
                    }
                }
            synchronized(lock) { inFlight[key] = job }
            job.invokeOnCompletion {
                synchronized(lock) { if (inFlight[key] === job) inFlight.remove(key) }
                runDue()
            }
        }
    }
