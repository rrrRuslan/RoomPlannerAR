package com.roomplannerar.core.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** [ConnectivityManager]-based source. Only a network with INTERNET and VALIDATED counts as online. */
class AndroidNetworkSource(
    context: Context,
) : NetworkSource {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    override fun events(): Flow<NetworkEvent> =
        callbackFlow {
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(NetworkEvent.Available(network.networkHandle))
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(
                            NetworkEvent.Capabilities(
                                network.networkHandle,
                                networkCapabilities.hasValidatedInternet(),
                            ),
                        )
                    }

                    override fun onLost(network: Network) {
                        trySend(NetworkEvent.Lost(network.networkHandle))
                    }
                }
            manager.registerDefaultNetworkCallback(callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }

    override fun snapshot(): NetworkEvent.Snapshot {
        val network = manager.activeNetwork
        val capabilities = network?.let(manager::getNetworkCapabilities)
        return NetworkEvent.Snapshot(network?.networkHandle, capabilities?.hasValidatedInternet() == true)
    }

    private fun NetworkCapabilities.hasValidatedInternet() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
