package com.roomplannerar.nativeapp

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Checks the merged manifest of the debug build (the release manifest is checked with aapt2 in CI notes). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeviceSupportManifestTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun deviceSupport_MinimumOsVersions_minSdkIs29() {
        assertEquals(29, context.applicationInfo.minSdkVersion)
    }

    @Test
    fun deviceSupport_PortraitOrientationOnly_mainActivityIsLockedToPortrait() {
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
    }

    @Test
    fun deviceSupport_ArRequirementDeclared_arRequiredFeatureAndMetaData() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_CONFIGURATIONS)
        val feature = info.reqFeatures.orEmpty().firstOrNull { it.name == "android.hardware.camera.ar" }
        assertNotNull(feature)
        assertTrue(feature!!.flags and FeatureInfo.FLAG_REQUIRED != 0)
        val app = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        assertEquals("required", app.metaData.getString("com.google.ar.core"))
    }

    @Test
    fun deviceSupport_ArRequirementDeclared_cameraPermissionIsNotRequestedYet() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions.orEmpty().contains("android.permission.CAMERA"))
    }
}
