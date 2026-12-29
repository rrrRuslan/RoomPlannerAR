package com.roomplannerar.core.data.launch

import com.roomplannerar.core.data.connectivity.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Why a screen asks not to be interrupted by a forced update screen (design.md, section 6). */
enum class BusyReason {
    /** AR placement or scanning, including before the result is saved or discarded. */
    ArSession,

    /** Design editing, and the catalog opened from the editor (decision A12). */
    DesignEditing,
}

/**
 * Registry of "busy" marks. Features hold a mark while the user must not be interrupted; the forced update screen
 * waits until the last mark is released. By default there are no marks (nothing is deferred).
 */
@Singleton
class BusyRegistry
    @Inject
    constructor() {
        private val ids = AtomicLong()
        private val lock = Any()
        private val holders = HashMap<Long, BusyReason>()
        private val busyState = MutableStateFlow(false)
        val isBusy: StateFlow<Boolean> = busyState.asStateFlow()

        /**
         * Returns a token: call [BusyToken.release] (or `close`) when the screen is left; release is idempotent.
         * The AR session and the design editor MUST hold a token for as long as the user must not be interrupted,
         * otherwise a forced update would cover them. The holders and [isBusy] change under one lock.
         */
        fun acquire(reason: BusyReason): BusyToken {
            val id = ids.incrementAndGet()
            synchronized(lock) {
                holders[id] = reason
                busyState.value = true
            }
            return BusyToken {
                synchronized(lock) {
                    holders.remove(id)
                    busyState.value = holders.isNotEmpty()
                }
            }
        }
    }

class BusyToken internal constructor(
    private val onRelease: () -> Unit,
) : AutoCloseable {
    fun release() = onRelease()

    override fun close() = release()
}

/** Process-wide state of the launch: whether the launch screens are done. */
@Singleton
class LaunchSession
    @Inject
    constructor() {
        private val completedState = MutableStateFlow(false)
        val completed: StateFlow<Boolean> = completedState.asStateFlow()

        fun complete() {
            completedState.value = true
        }
    }

/**
 * Forced update mid-session (design.md, section 6): [blocking] is true when the installed version is below the
 * minimum of the current (fresh or cached) configuration, the launch is over and nothing is busy. A fresh
 * configuration that no longer requires the update lifts it.
 */
@Singleton
class ForcedUpdateMonitor
    @Inject
    constructor(
        loader: LaunchDataLoader,
        installed: InstalledVersion,
        busy: BusyRegistry,
        session: LaunchSession,
        @ApplicationScope scope: CoroutineScope,
    ) {
        /** The current configuration requires an update, regardless of the launch phase or busy marks. */
        val required: StateFlow<Boolean> =
            loader.snapshot
                .map { snapshot ->
                    val policy = snapshot?.clientConfig?.let { ClientPolicy.fromClientConfig(it) }
                    UpdateDecider.decide(
                        policy = policy,
                        installed = installed.version,
                        configFresh = true,
                        duringLaunch = false,
                        later = null,
                        nowMillis = 0L,
                    ) == UpdateDecision.Forced
                }.stateIn(scope, SharingStarted.Eagerly, false)

        val blocking: StateFlow<Boolean> =
            combine(required, busy.isBusy, session.completed) { needed, isBusy, done -> needed && !isBusy && done }
                .stateIn(scope, SharingStarted.Eagerly, false)
    }

interface InstalledVersion {
    val version: AppVersion?
}

/** Marker of the first launch: set only after the splash animation played fully. Not in the cloud backup. */
interface FirstLaunchStore {
    fun isDone(): Boolean

    fun markDone()
}

class FileFirstLaunchStore(
    private val marker: File,
) : FirstLaunchStore {
    override fun isDone(): Boolean = marker.isFile

    override fun markDone() {
        try {
            marker.parentFile?.mkdirs()
            marker.writeText("1")
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            // The next launch just plays the full animation again.
        }
    }
}

/** Where the launch goes after the launch screens. */
sealed interface PostLaunchTarget {
    data object Home : PostLaunchTarget

    data object Onboarding : PostLaunchTarget

    /** The consent request comes first, [then] the rest. */
    data class Consent(
        val then: PostLaunchTarget,
    ) : PostLaunchTarget
}

fun interface PostLaunchRouter {
    suspend fun route(): PostLaunchTarget
}
