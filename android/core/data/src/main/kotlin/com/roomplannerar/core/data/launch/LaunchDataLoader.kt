package com.roomplannerar.core.data.launch

import com.roomplannerar.core.data.connectivity.AppForegroundState
import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.LaunchTransport
import com.roomplannerar.core.network.launch.TransportFailure
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Clock of the loader: monotonic (counts device sleep) for the deadline, wall clock for diagnostics. */
interface LaunchClock {
    fun nanoTime(): Long

    fun currentTimeMillis(): Long
}

/** Diagnostic events only: operation, status, reason, bytes, duration (design.md, section 5). Never bodies or URLs. */
fun interface LaunchDiagnostics {
    fun log(event: String)
}

/** The launch documents as seen by the features built on them (the catalog, later the guide). */
interface LaunchData {
    /** Null until the first attempt ends. */
    val snapshot: StateFlow<LaunchSnapshot?>

    /** True while an attempt runs. */
    val attemptActive: StateFlow<Boolean>

    /** A new attempt for the parts that are not fresh, or the result of the one already running. */
    suspend fun refresh(): LaunchSnapshot
}

/**
 * Loads the five launch documents (design.md, sections 1, 2 and 6). One attempt at a time for the whole app: a new
 * request joins the running one. Each operation is called at most once per attempt, only for parts that are not
 * fresh yet. Results are published together in [snapshot].
 */
@Singleton
@Suppress("TooManyFunctions") // one attempt algorithm in small steps; they share the loader state
class LaunchDataLoader
    @Inject
    constructor(
        private val transport: LaunchTransport,
        private val cache: LaunchCacheStore,
        private val connectivity: ConnectivityMonitor,
        private val foreground: AppForegroundState,
        private val retryCoordinator: ReconnectRetryCoordinator,
        private val clock: LaunchClock,
        private val diagnostics: LaunchDiagnostics,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : LaunchData {
        private val lock = Any()
        private var active: Deferred<LaunchSnapshot>? = null

        // Guarded by `lock`, like [slots]: the cache is read per part, in parallel with the other parts.
        private val cacheLoaded = HashSet<LaunchPart>()
        private var attempts = 0
        private val slots = HashMap<LaunchPart, PartSlot>()
        private val writeLock = Mutex()

        private val snapshotState = MutableStateFlow<LaunchSnapshot?>(null)
        private val activeState = MutableStateFlow(false)

        override val snapshot: StateFlow<LaunchSnapshot?> = snapshotState.asStateFlow()

        override val attemptActive: StateFlow<Boolean> = activeState.asStateFlow()

        /** Starts the cold-start attempt (idempotent: later calls join the running or ended one). */
        fun start() {
            synchronized(lock) { if (attempts == 0) startAttemptLocked() }
        }

        override suspend fun refresh(): LaunchSnapshot = synchronized(lock) { active ?: startAttemptLocked() }.await()

        private fun startAttemptLocked(): Deferred<LaunchSnapshot> {
            attempts++
            activeState.value = true
            val attempt = scope.async(io, start = CoroutineStart.LAZY) { runAttempt() }
            active = attempt
            attempt.invokeOnCompletion {
                synchronized(lock) {
                    if (active === attempt) active = null
                    // Derived from `active` under the same lock: a newer attempt keeps the flag set.
                    activeState.value = active != null
                }
            }
            attempt.start()
            return attempt
        }

        private sealed interface Outcome {
            class Fresh(
                val body: ByteArray,
                val etag: String?,
            ) : Outcome

            /** [connectionFailure]: no complete response, so the reason depends on the connection state. */
            class Failed(
                val connectionFailure: Boolean,
                val offlineGeneration: Int,
                val offlineAtFailure: Boolean = false,
            ) : Outcome
        }

        /**
         * An unexpected failure (cache read, validator, anything but cancellation) must not leave the launch on the
         * loading screen: the snapshot is always published, with the reason `server` for what is not fresh.
         */
        private suspend fun runAttempt(): LaunchSnapshot =
            try {
                runAttemptUnsafe()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Exception,
            ) {
                diagnostics.log("attempt_failed ${failure.javaClass.simpleName}")
                val current = synchronized(lock) { HashMap(slots) }
                val updated = HashMap(current)
                LaunchPart.entries.filter { current[it]?.fresh != true }.forEach { part ->
                    updated[part] =
                        PartSlot(current[part]?.body, current[part]?.etag, fresh = false, failure = PartFailure.Server)
                }
                publish(updated)
            }

        private suspend fun runAttemptUnsafe(): LaunchSnapshot {
            val deadline = clock.nanoTime() + TIMEOUT_NANOS
            if (synchronized(lock) { cacheLoaded.isEmpty() }) cache.cleanTemporaryFiles()
            val pending = synchronized(lock) { LaunchPart.entries.filter { slots[it]?.fresh != true } }
            // A state that is not "online" right at the start is often just not validated yet: wait up to 1 s for it
            // before the launch is declared offline (design.md, section 2, step 3, decision A2).
            val startedOffline = !awaitConnection(deadline)
            val offlineGeneration = AtomicInteger(0)
            val outcomes = ConcurrentHashMap<LaunchPart, Outcome>()
            val watcher = scope.launch { watchOffline(offlineGeneration) }
            try {
                // Offline: no request is sent at all, so a launch without network does not wait for the deadline.
                if (!startedOffline) {
                    withTimeoutOrNull(remainingMillis(deadline)) {
                        fetchAll(pending, deadline, offlineGeneration, outcomes)
                    }
                }
            } finally {
                watcher.cancel()
            }
            val offlineNow = !connectivity.isOnline.value
            val finalGeneration = offlineGeneration.get()
            loadMissingCopies(pending.filter { outcomes[it] !is Outcome.Fresh })
            val updated = synchronized(lock) { HashMap(slots) }
            pending.forEach { part ->
                updated[part] = settle(updated[part], outcomes[part], startedOffline, offlineNow, finalGeneration)
            }
            return publish(updated)
        }

        /**
         * The fetches of one attempt. The coroutine timeout runs on uptime and stands still while the device
         * sleeps, so every return to the foreground compares the monotonic clock with the deadline and ends the
         * attempt when it has passed (the parts that did not finish keep their cached copy).
         */
        private suspend fun fetchAll(
            pending: List<LaunchPart>,
            deadline: Long,
            offlineGeneration: AtomicInteger,
            outcomes: ConcurrentHashMap<LaunchPart, Outcome>,
        ) {
            try {
                coroutineScope {
                    launch {
                        foreground.isForeground.filter { it }.collect {
                            if (clock.nanoTime() >= deadline) throw DeadlinePassed()
                        }
                    }
                    pending
                        .map { part ->
                            async { fetchPartIsolated(part, deadline, offlineGeneration)?.let { outcomes[part] = it } }
                        }.awaitAll()
                    coroutineContext.cancelChildren()
                }
            } catch (
                @Suppress("SwallowedException") passed: DeadlinePassed,
            ) {
                // The attempt ends here; unfinished parts are settled by the caller.
            }
        }

        private class DeadlinePassed : RuntimeException()

        /** Applied together, once. */
        private fun publish(updated: HashMap<LaunchPart, PartSlot>): LaunchSnapshot {
            val result = LaunchSnapshot(updated)
            synchronized(lock) {
                slots.putAll(updated)
                snapshotState.value = result
                // Released before reporting: a retry started by the report must begin a new attempt.
                active = null
            }
            report(result)
            return result
        }

        private fun report(snapshot: LaunchSnapshot) {
            // Automatic retry only for an offline failure, and never on the launch error screen (row 6).
            val retry = snapshot.hasOfflineFailure && !snapshot.isServerErrorWithoutCatalog
            diagnostics.log("attempt=$attempts auto_retry=$retry")
            when {
                retry -> retryCoordinator.markFailed(RETRY_KEY) { refresh() }
                snapshot.hasOfflineFailure -> retryCoordinator.cancel(RETRY_KEY)
                else -> retryCoordinator.markSucceeded(RETRY_KEY)
            }
        }

        /** [startedOffline]: no request was sent. [offlineNow]: the connection state when the attempt ended. */
        private fun settle(
            old: PartSlot?,
            outcome: Outcome?,
            startedOffline: Boolean,
            offlineNow: Boolean,
            finalGeneration: Int,
        ): PartSlot {
            if (outcome is Outcome.Fresh) return PartSlot(outcome.body, outcome.etag, fresh = true, failure = null)
            // From the moment of failure to the end of the attempt the state was "none" at least once: offline.
            val offline =
                when (outcome) {
                    // No request sent (offline at the start), or the deadline: the state at that moment decides.
                    null -> {
                        startedOffline || offlineNow
                    }

                    is Outcome.Failed -> {
                        outcome.connectionFailure &&
                            (outcome.offlineAtFailure || outcome.offlineGeneration != finalGeneration || offlineNow)
                    }

                    is Outcome.Fresh -> {
                        false
                    }
                }
            return PartSlot(
                old?.body,
                old?.etag,
                fresh = false,
                failure = if (offline) PartFailure.Offline else PartFailure.Server,
            )
        }

        private suspend fun awaitConnection(deadline: Long): Boolean =
            connectivity.isOnline.value ||
                withTimeoutOrNull(minOf(STATE_WAIT_MILLIS, remainingMillis(deadline))) {
                    connectivity.isOnline.first { it }
                } == true

        private suspend fun watchOffline(generation: AtomicInteger) {
            connectivity.isOnline.collect { online -> if (!online) generation.incrementAndGet() }
        }

        private fun remainingMillis(deadline: Long): Long =
            ((deadline - clock.nanoTime()) / NANOS_PER_MILLI)
                .coerceAtLeast(
                    0,
                )

        /**
         * An unexpected failure of one part (anything but cancellation) is that part's `server` failure and does not
         * touch the other parts, which keep their fresh results ("Launch data parts are validated independently").
         */
        private suspend fun fetchPartIsolated(
            part: LaunchPart,
            deadline: Long,
            offlineGeneration: AtomicInteger,
        ): Outcome? =
            try {
                fetchPart(part, deadline, offlineGeneration)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Exception,
            ) {
                diagnostics.log("${part.operationId} part_failed ${failure.javaClass.simpleName}")
                Outcome.Failed(connectionFailure = false, offlineGeneration = offlineGeneration.get())
            }

        /**
         * Copies not read during the fetches: no request was sent (offline), or the attempt ended in the middle of the
         * reading (the deadline passed while the app was suspended). A valid copy must not be lost because of that.
         */
        private suspend fun loadMissingCopies(parts: List<LaunchPart>) =
            coroutineScope {
                parts.forEach { part ->
                    launch {
                        try {
                            loadCached(part)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (
                            @Suppress("TooGenericExceptionCaught") failure: Exception,
                        ) {
                            diagnostics.log("${part.operationId} cache_read_failed ${failure.javaClass.simpleName}")
                        }
                    }
                }
            }

        /** The part's own cache copy; a request waits only for this read, not for the other parts' reads. */
        private suspend fun loadCached(part: LaunchPart): PartSlot? {
            if (synchronized(lock) { part !in cacheLoaded }) {
                val cached = withContext(io) { cache.read(part) }
                synchronized(lock) {
                    if (cacheLoaded.add(part) && cached != null && slots[part] == null) {
                        slots[part] = PartSlot(cached.body, cached.etag, fresh = false, failure = null)
                    }
                }
            }
            return synchronized(lock) { slots[part] }
        }

        /** Null when the attempt ended before this part finished (the part keeps its cached copy). */
        private suspend fun fetchPart(
            part: LaunchPart,
            deadline: Long,
            offlineGeneration: AtomicInteger,
        ): Outcome? {
            val cached = loadCached(part)
            val etag = cached?.etag?.takeIf { cached.body != null }
            val result = transport.fetch(part, etag)
            if (clock.nanoTime() >= deadline) return null // a response after the deadline is discarded
            return when (result) {
                is TransportResult.Ok -> {
                    acceptBody(part, result)
                }

                TransportResult.NotModified -> {
                    val cachedBody = cached?.body
                    if (etag != null && cachedBody != null) {
                        Outcome.Fresh(cachedBody, cached.etag)
                    } else {
                        diagnostics.log("${part.operationId} unexpected_304")
                        Outcome.Failed(connectionFailure = false, offlineGeneration = offlineGeneration.get())
                    }
                }

                is TransportResult.Failed -> {
                    diagnostics.log(
                        "${part.operationId} ${result.failure} status=${result.status} retryAfter=${result.retryAfter}",
                    )
                    val network = result.failure == TransportFailure.Network
                    val generation = offlineGeneration.get()
                    // The socket error often arrives before the network event: wait briefly for the state change.
                    if (network) {
                        val wait = minOf(STATE_WAIT_MILLIS, remainingMillis(deadline))
                        withTimeoutOrNull(wait) { connectivity.isOnline.first { !it } }
                    }
                    Outcome.Failed(network, generation, offlineAtFailure = network && !connectivity.isOnline.value)
                }
            }
        }

        private suspend fun acceptBody(
            part: LaunchPart,
            result: TransportResult.Ok,
        ): Outcome {
            val valid = withContext(io) { LaunchDocumentValidator.isValid(part, result.body) }
            if (!valid) {
                diagnostics.log("${part.operationId} invalid_structure bytes=${result.body.size}")
                return Outcome.Failed(connectionFailure = false, offlineGeneration = 0)
            }
            // The write does not delay the launch and its failure does not matter to the user.
            scope.launch(io) {
                writeLock.withLock {
                    if (!cache.write(part, result.etag, result.body, clock.currentTimeMillis())) {
                        diagnostics.log("${part.operationId} cache_write_failed")
                    }
                }
            }
            return Outcome.Fresh(result.body, result.etag)
        }

        private companion object {
            const val RETRY_KEY = "launch-data"
            const val NANOS_PER_MILLI = 1_000_000L
            val TIMEOUT_NANOS = 10.seconds.inWholeNanoseconds
            val STATE_WAIT_MILLIS = 1.seconds.inWholeMilliseconds
        }
    }
