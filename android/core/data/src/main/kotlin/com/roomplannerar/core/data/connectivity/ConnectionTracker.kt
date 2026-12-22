package com.roomplannerar.core.data.connectivity

/** Platform-neutral network events, so the connection rules can be tested without a device. */
sealed interface NetworkEvent {
    /** The system selected [networkId] as the default network; it may not be validated yet. */
    data class Available(
        val networkId: Long,
    ) : NetworkEvent

    /** Capabilities of the default network changed; [hasInternet] means INTERNET and VALIDATED. */
    data class Capabilities(
        val networkId: Long,
        val hasInternet: Boolean,
    ) : NetworkEvent

    data class Lost(
        val networkId: Long,
    ) : NetworkEvent

    /** Full re-read of the system state (app start, return to foreground). [networkId] is null without a network. */
    data class Snapshot(
        val networkId: Long?,
        val hasInternet: Boolean,
    ) : NetworkEvent
}

/**
 * Reduces [NetworkEvent]s to a single "has internet" flag (openspec `connectivity`, "Connection state is tracked").
 * - A network without a validated internet connection (captive portal) counts as offline.
 * - Wi-Fi to mobile switching: the new network becomes current, the old one's `Lost` is ignored,
 *   the state does not drop.
 */
class ConnectionTracker(
    initialOnline: Boolean,
) {
    private var currentId: Long? = null

    var online: Boolean = initialOnline
        private set

    fun reduce(event: NetworkEvent): Boolean {
        when (event) {
            is NetworkEvent.Available -> {
                currentId = event.networkId
            }

            is NetworkEvent.Capabilities -> {
                currentId = event.networkId
                online = event.hasInternet
            }

            is NetworkEvent.Lost -> {
                if (event.networkId == currentId) {
                    currentId = null
                    online = false
                }
            }

            is NetworkEvent.Snapshot -> {
                currentId = event.networkId
                online = event.networkId != null && event.hasInternet
            }
        }
        return online
    }
}
