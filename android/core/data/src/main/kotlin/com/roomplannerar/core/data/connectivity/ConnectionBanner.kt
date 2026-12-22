package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

enum class ConnectionBanner { None, Lost, Restored }

private val LOST_DELAY = 2.seconds
private val RESTORED_DURATION = 3.seconds // spec: hides itself in 2-4 s; design picks 3 s

/**
 * Banner rules of openspec `connectivity` ("Connection lost banner", "Connection restored banner").
 * - Lost appears after [lostDelay] without connection; shorter outages show nothing.
 * - Restored replaces Lost, hides after [restoredDuration]; it never appears without a prior Lost.
 * - Going offline while Restored is visible hides it at once.
 * - [enabled] (foreground and not suppressed): while false nothing is shown; the banner is shown on return.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun connectionBannerFlow(
    online: Flow<Boolean>,
    enabled: Flow<Boolean>,
    lostDelay: Duration = LOST_DELAY,
    restoredDuration: Duration = RESTORED_DURATION,
): Flow<ConnectionBanner> {
    val raw =
        channelFlow {
            var lostShown = false
            online.distinctUntilChanged().collectLatest { isOnline ->
                when {
                    !isOnline -> {
                        if (!lostShown) send(ConnectionBanner.None)
                        delay(lostDelay)
                        enabled.first { it }
                        lostShown = true
                        send(ConnectionBanner.Lost)
                    }

                    lostShown -> {
                        // Hidden in the background: drop the stale Lost.
                        if (!enabled.first()) send(ConnectionBanner.None)
                        enabled.first { it }
                        lostShown = false
                        send(ConnectionBanner.Restored)
                        delay(restoredDuration)
                        send(ConnectionBanner.None)
                    }

                    else -> {
                        send(ConnectionBanner.None)
                    }
                }
            }
        }
    return combine(raw.onStart { emit(ConnectionBanner.None) }, enabled) { banner, isEnabled ->
        if (isEnabled) banner else ConnectionBanner.None
    }.distinctUntilChanged()
}

/**
 * App-wide banner state. [setSuppressed] is the hook for screens that must show no banner (the splash screen):
 * while suppressed the banner stays hidden, and appears right after if the connection is still missing.
 */
@Singleton
class ConnectionBannerController
    @Inject
    constructor(
        connectivity: ConnectivityMonitor,
        foreground: AppForegroundState,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val suppressed = MutableStateFlow(false)

        val banner: StateFlow<ConnectionBanner> =
            connectionBannerFlow(
                online = connectivity.isOnline,
                enabled = combine(foreground.isForeground, suppressed) { fg, hidden -> fg && !hidden },
            ).stateIn(scope, SharingStarted.Eagerly, ConnectionBanner.None)

        fun setSuppressed(value: Boolean) {
            suppressed.value = value
        }
    }
