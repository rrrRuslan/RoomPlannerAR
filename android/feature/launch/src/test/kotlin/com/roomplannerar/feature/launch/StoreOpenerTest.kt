package com.roomplannerar.feature.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreOpenerTest {
    private val url = "market://details?id=com.roomplannerar.native"

    @Test
    fun appLaunch_updateActionOpensTheStorePage_linkIsStartedWhenAHandlerExists() {
        val context = mockk<Context>(relaxed = true)
        assertTrue(openStoreLink(context, url))
    }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_noHandlerGivesFalse() {
        val context = mockk<Context> { every { startActivity(any<Intent>()) } throws ActivityNotFoundException() }
        assertFalse(openStoreLink(context, url))
    }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_securityExceptionGivesFalse() {
        val context = mockk<Context> { every { startActivity(any<Intent>()) } throws SecurityException("not exported") }
        assertFalse(openStoreLink(context, url))
    }
}
