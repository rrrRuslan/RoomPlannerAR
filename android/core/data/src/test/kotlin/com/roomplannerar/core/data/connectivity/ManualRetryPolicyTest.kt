package com.roomplannerar.core.data.connectivity

import org.junit.Assert.assertEquals
import org.junit.Test

class ManualRetryPolicyTest {
    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_noConnectionIsOffline() {
        assertEquals(FailureKind.Offline, ManualRetryPolicy(FakeMonitor(online = false)).classifyFailure())
    }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_failureWhileConnectedIsError() {
        assertEquals(FailureKind.Error, ManualRetryPolicy(FakeMonitor(online = true)).classifyFailure())
    }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_manualRetryWhileOfflineStaysOffline() {
        assertEquals(ManualRetryDecision.StillOffline, ManualRetryPolicy(FakeMonitor(online = false)).onManualRetry())
    }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_manualRetryWhenConnectedProceeds() {
        assertEquals(ManualRetryDecision.Proceed, ManualRetryPolicy(FakeMonitor(online = true)).onManualRetry())
    }
}
