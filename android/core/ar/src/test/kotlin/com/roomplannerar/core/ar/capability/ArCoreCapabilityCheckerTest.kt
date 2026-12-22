package com.roomplannerar.core.ar.capability

import com.google.ar.core.ArCoreApk.Availability
import com.google.ar.core.exceptions.FatalException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeArCorePlatform : ArCorePlatform {
    var availability: () -> Availability = { Availability.SUPPORTED_INSTALLED }
    var pending: CompletableDeferred<Unit>? = null
    var cameraPermission = true
    var depth: () -> Boolean = { true }
    var depthChecks = 0

    override suspend fun availability(): Availability {
        pending?.await()
        return availability.invoke()
    }

    override fun hasCameraPermission() = cameraPermission

    override suspend fun isDepthSupported(): Boolean {
        depthChecks++
        return depth()
    }
}

class ArCoreCapabilityCheckerTest {
    private val arCore = FakeArCorePlatform()
    private var online = true
    private val logged = mutableListOf<Exception>()
    private val checker = ArCoreCapabilityChecker(arCore, { online }, { _, error -> logged += error })

    @Test
    fun deviceSupport_onDeviceArSupportDetection_androidWithArCoreServicesIsDetectedOffline() =
        runTest {
            online = false

            val profile = checker.check()

            assertEquals(
                DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY, DepthSupport.SUPPORTED),
                profile,
            )
            assertTrue(profile.canStartSession && profile.designsAvailable && profile.scansAvailable)
            assertTrue(profile.occlusionAvailable)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_androidWithoutArCoreServicesCannotBeCheckedOffline() =
        runTest {
            online = false
            listOf(Availability.UNKNOWN_TIMED_OUT, Availability.UNKNOWN_ERROR, Availability.UNKNOWN_CHECKING).forEach {
                arCore.availability = { it }
                val profile = checker.check()
                assertEquals("$it", DeviceCapabilityProfile(ArSupport.UNDETERMINED_OFFLINE), profile)
                assertFalse(profile.canStartSession || profile.designsAvailable || profile.scansAvailable)
            }

            // Retry after the network is back acts on the new result.
            online = true
            arCore.availability = { Availability.SUPPORTED_NOT_INSTALLED }
            assertEquals(
                DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.NOT_INSTALLED),
                checker.check(),
            )
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_androidCheckIsStillInProgress() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            arCore.pending = gate

            val check = async { checker.check() }
            runCurrent()
            assertFalse(check.isCompleted)

            gate.complete(Unit)
            assertEquals(ArSupport.SUPPORTED, check.await().arSupport)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_androidCheckEndsWithoutResultWhileOnline() =
        runTest {
            arCore.availability = { Availability.UNKNOWN_TIMED_OUT }
            assertEquals(DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR), checker.check())

            // The repeated check on AR entry acts on its own result.
            arCore.availability = { Availability.SUPPORTED_INSTALLED }
            assertTrue(checker.check().canStartSession)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_arServicesRemovedWhileInBackground() =
        runTest {
            assertTrue(checker.check().canStartSession)

            arCore.availability = { Availability.SUPPORTED_NOT_INSTALLED }
            val profile = checker.check()

            assertFalse(profile.canStartSession)
            assertEquals(ArServicesState.NOT_INSTALLED, profile.arServices)
            assertTrue(profile.designsAvailable && profile.scansAvailable)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_profileReadErrorIsUndeterminedNotUnsupported() =
        runTest {
            val failure = FatalException("boom")
            arCore.availability = { throw failure }

            for (network in listOf(true, false)) {
                online = network
                assertEquals(DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR), checker.check())
            }
            assertEquals(listOf<Exception>(failure, failure), logged)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_outdatedServicesAreReported() =
        runTest {
            arCore.availability = { Availability.SUPPORTED_APK_TOO_OLD }

            assertEquals(DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.OUTDATED), checker.check())
            assertEquals(0, arCore.depthChecks)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_depthIsUnknownWithoutCameraPermission() =
        runTest {
            arCore.cameraPermission = false

            val profile = checker.check()

            assertEquals(DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY), profile)
            assertFalse(profile.occlusionAvailable)
            assertEquals(0, arCore.depthChecks)

            arCore.cameraPermission = true
            assertEquals(DepthSupport.SUPPORTED, checker.check().depth)
        }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_sessionFailureRefinesTheProfile() =
        runTest {
            val ready = DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY)
            mapOf(
                UnavailableDeviceNotCompatibleException() to DeviceCapabilityProfile(ArSupport.UNSUPPORTED),
                UnavailableArcoreNotInstalledException() to ready.copy(arServices = ArServicesState.NOT_INSTALLED),
                UnavailableApkTooOldException() to ready.copy(arServices = ArServicesState.OUTDATED),
                UnavailableSdkTooOldException() to DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR),
                SecurityException() to ready,
            ).forEach { (error, expected) ->
                arCore.depth = { throw error }
                assertEquals("$error", expected, checker.check())
            }
        }

    @Test
    fun deviceSupport_unsupportedDeviceState_unsupportedResultKnownOnDeviceOffline() =
        runTest {
            online = false
            arCore.availability = { Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE }

            val profile = checker.check()

            assertEquals(DeviceCapabilityProfile(ArSupport.UNSUPPORTED), profile)
            assertFalse(profile.canStartSession || profile.designsAvailable || profile.scansAvailable)
        }

    @Test
    fun deviceSupport_scanMethodByDeviceCapability_androidWithoutDepthApiOffersGuidedCaptureOnly() =
        runTest {
            arCore.depth = { false }

            val profile = checker.check()

            assertEquals(DepthSupport.UNSUPPORTED, profile.depth)
            assertEquals(setOf(ScanMethod.GUIDED_CORNERS), profile.scanMethods)
            assertFalse(profile.occlusionAvailable)
        }

    @Test
    fun deviceSupport_scanMethodByDeviceCapability_androidWithDepthApiKeepsGuidedCapture() =
        runTest {
            val profile = checker.check()

            assertEquals(DepthSupport.SUPPORTED, profile.depth)
            assertEquals(setOf(ScanMethod.GUIDED_CORNERS), profile.scanMethods)
        }
}
