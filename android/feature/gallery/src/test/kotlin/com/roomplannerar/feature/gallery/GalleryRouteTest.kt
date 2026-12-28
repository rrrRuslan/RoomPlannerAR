package com.roomplannerar.feature.gallery

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.testing.FakeGalleryRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant

/** The route with a real view model: what a double tap does to the navigation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
class GalleryRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val repository = FakeGalleryRepository()
    private var opened = 0
    private var guides = 0

    private fun show(
        creating: Boolean = false,
        opening: Boolean = false,
    ) {
        val viewModel =
            GalleryViewModel(
                repository,
                { Clock.systemUTC() },
                SavedStateHandle(),
                DeviceCapabilityChecker { DeviceCapabilityProfile(ArSupport.SUPPORTED) },
            )
        runBlocking { repository.emit(listOf(GalleryItem("1", GalleryItemKind.Design, "Kitchen", Instant.EPOCH))) }
        composeRule.setContent {
            RoomPlannerTheme {
                GalleryRoute(
                    onCreate = {},
                    onOpenComingSoon = { opened++ },
                    onOpenGuide = { guides++ },
                    creating = creating,
                    opening = opening,
                    viewModel = viewModel,
                )
            }
        }
    }

    private fun doubleTap(description: String) {
        repeat(2) {
            composeRule.onNodeWithContentDescription(description, substring = true).performClick()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun gallery_createActionsOnTheMainScreen_doubleTapOnACardOpensOneScreen() {
        show()

        doubleTap("Kitchen, ")

        assertEquals(1, opened)
    }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_busyActionIsReadAsChecking() {
        composeRule.mainClock.autoAdvance = false // the spinner never stops
        show(creating = true)

        composeRule.onNodeWithContentDescription("Checking AR support").assertIsNotEnabled()
    }

    @Test
    fun arSessionSetup_newDesignOpensTheArSession_openingActionIsReadAsStarting() {
        composeRule.mainClock.autoAdvance = false // the spinner never stops
        show(opening = true)
        // The gallery's own device check has to answer first.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Starting").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Checking AR support").assertDoesNotExist()
    }

    @Test
    fun gallery_galleryMainScreen_doubleTapOnTheGuideOpensOneScreen() {
        show()

        doubleTap("Open guide")

        assertEquals(1, guides)
        assertEquals(0, opened)
    }
}
