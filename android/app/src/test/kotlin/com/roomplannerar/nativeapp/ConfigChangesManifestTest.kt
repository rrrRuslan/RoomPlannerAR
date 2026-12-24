package com.roomplannerar.nativeapp

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ConfigChangesManifestTest {
    /** The AR session is inside the camera view, so a recreated activity would lose the scan. */
    @Test
    fun arSessionSetup_backgroundingAndReturningToTheArSession_settingsChangeKeepsTheActivity() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val activity =
            context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        val handled =
            listOf(
                ActivityInfo.CONFIG_ORIENTATION,
                ActivityInfo.CONFIG_KEYBOARD_HIDDEN,
                ActivityInfo.CONFIG_KEYBOARD,
                ActivityInfo.CONFIG_SCREEN_SIZE,
                ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE,
                ActivityInfo.CONFIG_LOCALE,
                ActivityInfo.CONFIG_LAYOUT_DIRECTION,
                ActivityInfo.CONFIG_FONT_SCALE,
                ActivityInfo.CONFIG_SCREEN_LAYOUT,
                ActivityInfo.CONFIG_DENSITY,
                ActivityInfo.CONFIG_UI_MODE,
            ).reduce(Int::or)

        assertEquals(handled, activity.configChanges and handled)
    }
}
