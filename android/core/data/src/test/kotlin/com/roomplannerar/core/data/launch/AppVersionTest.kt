package com.roomplannerar.core.data.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun v(text: String) = AppVersion.parse(text)!!

    @Test
    fun appLaunch_versionComparison_numericComparison() {
        assertTrue(v("2.10.0") > v("2.9.3"))
    }

    @Test
    fun appLaunch_versionComparison_missingComponentsAreZero() {
        assertEquals(0, v("2.1").compareTo(v("2.1.0")))
    }

    @Test
    fun appLaunch_versionComparison_buildNumberAndSuffixAreIgnored() {
        assertEquals(0, v("2.1.0+15").compareTo(v("2.1.0")))
        assertEquals(0, v("2.1.0-beta").compareTo(v("2.1.0")))
        assertEquals(0, v("2.01.0").compareTo(v("2.1.0")))
    }

    @Test
    fun appLaunch_versionComparison_invalidValuesAreRejected() {
        listOf("abc", "", "-beta", "v2.1.0", " 2.1.0", "2..1", "2.1.0.4", "1234567890.0").forEach {
            assertNull("'$it' must be invalid", AppVersion.parse(it))
        }
        assertNull(AppVersion.parse(null))
        assertNotNull(AppVersion.parse("123456789.0.0"))
    }

    @Test
    fun appLaunch_versionComparison_onlyOneVersionValueIsValid() {
        val body = """{"clients":{"androidNative":{"minVersion":"bad","recommendedVersion":"2.1.0"}}}"""
        val policy = ClientPolicy.fromClientConfig(body.toByteArray())!!
        assertNull(policy.minVersion)
        assertEquals(v("2.1.0"), policy.recommendedVersion)
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_versionsAreSetPerClient() {
        val body = """{"clients":{"flutterIos":{"minVersion":"9.0.0"},"androidNative":{"minVersion":"1.2.0"}}}"""
        assertEquals(v("1.2.0"), ClientPolicy.fromClientConfig(body.toByteArray())!!.minVersion)
        assertNull(ClientPolicy.fromClientConfig("""{"clients":{"flutterIos":{}}}""".toByteArray()))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_unusableClientConfigGivesNoPolicy() {
        val bad = """{"clients":{"androidNative":{"minVersion":NaN}}}"""
        assertNull(ClientPolicy.fromClientConfig(bad.toByteArray()))
        assertNull(ClientPolicy.fromClientConfig("""{"clients":{"androidNative":{}}} x""".toByteArray()))
    }
}
