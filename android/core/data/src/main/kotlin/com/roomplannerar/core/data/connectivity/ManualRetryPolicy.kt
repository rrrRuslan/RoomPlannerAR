package com.roomplannerar.core.data.connectivity

import javax.inject.Inject

enum class FailureKind { Offline, Error }

sealed interface ManualRetryDecision {
    /** Connected: start loading (the screen shows Loading, then content or empty). */
    data object Proceed : ManualRetryDecision

    /** Still offline: the screen stays in Offline and shows visible feedback. */
    data object StillOffline : ManualRetryDecision
}

/** Shared rules for failed loads and the «Retry» button. */
class ManualRetryPolicy
    @Inject
    constructor(
        private val connectivity: ConnectivityMonitor,
    ) {
        /** Offline when there is no connection, error when the connection exists but the request failed. */
        fun classifyFailure(): FailureKind = if (connectivity.isOnline.value) FailureKind.Error else FailureKind.Offline

        fun onManualRetry(): ManualRetryDecision =
            if (connectivity.isOnline.value) ManualRetryDecision.Proceed else ManualRetryDecision.StillOffline
    }
