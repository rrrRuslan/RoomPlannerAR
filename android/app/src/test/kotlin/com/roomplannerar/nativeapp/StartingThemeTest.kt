package com.roomplannerar.nativeapp

import android.app.Application
import android.content.Context
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The theme of the launcher activity (launch.md, "Системні екрани перед splash"): black, icon only on Android 12+. */
abstract class StartingThemeTestBase {
    private val context: Context = ApplicationProvider.getApplicationContext()

    protected fun attribute(name: String): TypedValue {
        val id = context.resources.getIdentifier(name, "attr", context.packageName)
        assertNotEquals("attribute $name exists", 0, id)
        val theme = context.resources.newTheme().apply { applyStyle(R.style.Theme_RoomPlanner_Starting, true) }
        return TypedValue().also { assertEquals(true, theme.resolveAttribute(id, it, false)) }
    }

    /** The resource a reference attribute points to (not resolved further). */
    protected fun target(name: String): Int =
        attribute(name).let { if (it.type == TypedValue.TYPE_REFERENCE) it.data else it.resourceId }

    protected fun assertCommon() {
        assertEquals(R.color.launch_black, target("windowSplashScreenBackground"))
        assertEquals(R.style.Theme_RoomPlanner, target("postSplashScreenTheme"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class StartingThemeApi30Test : StartingThemeTestBase() {
    @Test
    fun appLaunch_brandedSplashOnColdStart_androidTenToElevenStartsBlackWithoutAnIcon() {
        assertCommon()
        assertEquals(android.R.color.transparent, target("windowSplashScreenAnimatedIcon"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StartingThemeApi35Test : StartingThemeTestBase() {
    @Test
    fun appLaunch_brandedSplashOnColdStart_androidTwelveAndUpStartsBlackWithTheAppIcon() {
        assertCommon()
        assertEquals(R.drawable.ic_launcher, target("windowSplashScreenAnimatedIcon"))
    }
}
