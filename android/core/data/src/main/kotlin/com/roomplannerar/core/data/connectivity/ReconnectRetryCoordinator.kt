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
        private var restoredSinceFailure = false
        private var wasOnline = connectivity.isOnline.value

        init {
            scope.launch {
                combine(connectivity.isOnline, foreground.isForeground) { online, fg -> online to fg }
                    .collect { (online, fg) -> onState(online, fg) }
            }
        }

        fun markFailed(
            key: String,
            retry: suspend () -> Unit,
        ) {
            synchronized(lock) { pending[key] = retry }
        }

        fun markSucceeded(key: String) {
            synchronized(lock) { pending.remove(key) }
        }

        private fun onState(
            online: Boolean,
            foreground: Boolean,
        ) {
            val toRun =
                synchronized(lock) {
                    if (online && !wasOnline) restoredSinceFailure = true
                    if (!online) restoredSinceFailure = false
                    wasOnline = online
                    if (online && foreground && restoredSinceFailure) {
                        restoredSinceFailure = false
                        takePending()
                    } else {
                        emptyList()
                    }
                }
            toRun.forEach { (key, retry) -> launchRetry(key, retry) }
        }

        private fun takePending(): List<Pair<String, suspend () -> Unit>> {
            val result = mutableListOf<Pair<String, suspend () -> Unit>>()
            val iterator = pending.iterator()
            while (iterator.hasNext()) {
                val (key, retry) = iterator.next()
                if (inFlight[key]?.isActive != true) {
                    result += key to retry
                    iterator.remove()
                }
            }
            return result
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
        }
    }
