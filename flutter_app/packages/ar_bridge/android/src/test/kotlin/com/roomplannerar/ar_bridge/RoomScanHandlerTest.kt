package com.roomplannerar.ar_bridge

import io.flutter.plugin.common.MethodChannel
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomScanHandlerTest {
    private val handler = RoomScanHandler()
    private val result = mockk<MethodChannel.Result>(relaxed = true)

    @Test
    fun roomScan_startANewScan_notSupportedOnAndroidYet() {
        assertTrue(handler.handle("openScan", result))
        verify { result.error("notSupported", any(), null) }

        // Leaving the screen is not an error.
        assertTrue(handler.handle("closeScan", result))
        verify { result.success(null) }

        assertFalse(handler.handle("scan", result))
    }
}
