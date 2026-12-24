package com.roomplannerar.ar_bridge

import android.app.Activity
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import io.flutter.plugin.common.MethodChannel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ArServicesHandlerTest {
    private val activity = mockk<Activity>()
    private val answers = mutableListOf<Any?>()
    private val result =
        mockk<MethodChannel.Result> {
            every { success(captureNullable(answers)) } returns Unit
        }
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_everyResultReachesDart() {
        val wireResults = JSONArray(File("../test/fixtures/ar_services_install_results.json").readText())
        val expected = List(wireResults.length()) { wireResults.get(it) }

        ArServicesInstallResult.entries.forEach { outcome ->
            ArServicesHandler({ outcome }, scope).handle(activity, result)
        }

        assertEquals(expected, answers)
    }

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_lostActivityEndsTheInstallation() {
        val handler = ArServicesHandler({ awaitCancellation() }, scope)

        handler.handle(activity, result)
        assertEquals(emptyList<Any?>(), answers)
        handler.onActivityLost()
        handler.handle(activity = null, result)

        assertEquals(listOf<Any?>("failed", "failed"), answers)
    }
}
