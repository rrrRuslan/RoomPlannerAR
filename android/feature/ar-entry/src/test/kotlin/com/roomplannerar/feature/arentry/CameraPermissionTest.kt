package com.roomplannerar.feature.arentry

import com.roomplannerar.core.data.flags.FileFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CameraPermissionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val flag by lazy { FileFlag(folder.root.resolve("flags/camera-denied")) }

    private val refused by lazy { FileFlag(folder.root.resolve("flags/camera-refused")) }

    /** A new object every time: nothing but the flags survives between actions. */
    private fun status(
        granted: Boolean = false,
        rationale: Boolean = false,
        policy: Boolean = false,
    ) = CameraPermission(flag, refused).status(CameraFacts(granted, rationale, policy))

    @Test
    fun permissions_ExplanationPrecedesTheFirstSystemRequest_neverAskedIsRequestable() {
        assertEquals(CameraStatus.Requestable, status())
    }

    @Test
    fun permissions_RepeatedRequestAfterADenial_oneDenialAsksAgain() {
        assertEquals(CameraStatus.Requestable, status(rationale = true))
    }

    @Test
    fun permissions_RepeatedRequestAfterADenial_noRationaleAfterADenialNeedsSettings() {
        status(rationale = true)

        assertEquals(CameraStatus.NeedsSettings, status())
    }

    @Test
    fun permissions_RepeatedRequestAfterADenial_closedRequestIsNotPermanent() {
        status()

        assertEquals(CameraStatus.Requestable, status())
    }

    @Test
    fun permissions_PermissionStatusIsCheckedBeforeEveryAction_aGrantForgetsTheDenial() {
        status(rationale = true)
        assertEquals(CameraStatus.Granted, status(granted = true))

        // A one-time grant that expired.
        assertFalse(flag.isSet())
        assertEquals(CameraStatus.Requestable, status())
    }

    @Test
    fun permissions_PermissionBlockedByPolicyIsReportedWithoutSettings_beatsAGrantAndADenial() {
        assertEquals(CameraStatus.BlockedByPolicy, status(granted = true, policy = true))
        status(rationale = true)
        assertEquals(CameraStatus.BlockedByPolicy, status(policy = true))
    }
}
