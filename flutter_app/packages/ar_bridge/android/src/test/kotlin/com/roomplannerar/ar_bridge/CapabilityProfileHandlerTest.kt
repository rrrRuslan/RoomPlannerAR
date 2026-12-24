package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import io.flutter.plugin.common.MethodChannel
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class CapabilityProfileHandlerTest {
    /** The wire examples shared with the Dart and Swift tests. */
    private val wireExamples = JSONObject(File("../test/fixtures/capability_profiles.json").readText())

    private val nativeProfiles =
        mapOf(
            "supportedReadyDepthSupported" to supported(ArServicesState.READY, DepthSupport.SUPPORTED),
            "supportedReadyDepthUnsupported" to supported(ArServicesState.READY, DepthSupport.UNSUPPORTED),
            "supportedReadyDepthUnknown" to supported(ArServicesState.READY, DepthSupport.UNKNOWN),
            "supportedNotInstalled" to supported(ArServicesState.NOT_INSTALLED, DepthSupport.UNKNOWN),
            "supportedOutdated" to supported(ArServicesState.OUTDATED, DepthSupport.UNKNOWN),
            "unsupported" to DeviceCapabilityProfile(ArSupport.UNSUPPORTED),
            "undeterminedOffline" to DeviceCapabilityProfile(ArSupport.UNDETERMINED_OFFLINE),
            "undeterminedError" to DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR),
        )

    @Test
    fun deviceSupport_consistentCapabilityRulesAcrossClients_wireProfileEqualsNativeProfile() {
        val expected = wireExamples.getJSONObject("android").toKotlin()

        assertEquals(expected, nativeProfiles.mapValues { (_, profile) -> answerOf { profile } })
    }

    @Test
    fun deviceSupport_consistentCapabilityRulesAcrossClients_unreadableProfileIsAnError() {
        val result = mockk<MethodChannel.Result>(relaxed = true)

        handler { error("ARCore is broken") }.handle(result)

        verify(exactly = 1) {
            result.error(CapabilityProfileHandler.ERROR_CODE, "ARCore is broken", null)
        }
        confirmVerified(result)
    }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_everyRequestChecksTheDeviceAgain() {
        val profiles = nativeProfiles.values.iterator()
        val handler = handler { profiles.next() }
        val answers = List(2) { mockk<MethodChannel.Result>(relaxed = true).also(handler::handle) }

        nativeProfiles.values.take(2).zip(answers).forEach { (profile, result) ->
            verify(exactly = 1) { result.success(profile.toWire()) }
        }
    }

    private fun handler(checker: DeviceCapabilityChecker) =
        CapabilityProfileHandler(checker, CoroutineScope(Dispatchers.Unconfined))

    private fun answerOf(checker: DeviceCapabilityChecker): Any? {
        val answers = mutableListOf<Any?>()
        val result = mockk<MethodChannel.Result>()
        every { result.success(captureNullable(answers)) } returns Unit
        handler(checker).handle(result)
        return answers.single()
    }

    private fun supported(
        services: ArServicesState,
        depth: DepthSupport,
    ) = DeviceCapabilityProfile(ArSupport.SUPPORTED, services, depth)
}

/** JSON of the shared wire examples as the maps and lists of the channel. */
internal fun Any.toKotlin(): Any =
    when (this) {
        is JSONObject -> keys().asSequence().associateWith { get(it).toKotlin() }
        is JSONArray -> List(length()) { get(it).toKotlin() }
        else -> this
    }
