package com.roomplannerar.feature.guide

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GuideRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var env: GuideTestEnv
    private var closed = 0

    @After
    fun close() = env.close()

    private fun show(snapshot: com.roomplannerar.core.data.launch.LaunchSnapshot = guideSnapshot()) {
        env = GuideTestEnv(folder.root, snapshot)
        val viewModel = env.viewModel()
        composeRule.setContent { RoomPlannerTheme { GuideHost(onClose = { closed++ }, viewModel = viewModel) } }
    }

    private fun press(text: String) {
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun userGuide_guideEntryOnTheMainScreen_menuHasItsTitleAndBack() {
        show()
        composeRule.onNodeWithText("User Guide").assert(isHeading)
        composeRule.onNodeWithText("Designs").assert(isHeading)
        composeRule.onNodeWithText("Scans").assert(isHeading)

        composeRule.onNodeWithContentDescription("Back").performClick()
        back()

        assertEquals(2, closed)
    }

    @Test
    fun userGuide_guideEntryOnTheMainScreen_openTheGuideOffline() {
        show(guideSnapshot())
        env.connectivity.isOnline.value = false
        composeRule.onNodeWithText("Placing your first model").assertExists()
    }

    @Test
    fun userGuide_guidePlayerNavigation_openATopicAndBackToTheMenu() {
        show()
        press("Saving and restoring a design")
        composeRule.onNodeWithText("2 of 2").assertExists()
        composeRule.onNodeWithText("Designs").assert(isHeading)

        back()

        composeRule.onNodeWithText("User Guide").assertExists()
        assertEquals(0, closed)
    }

    @Test
    fun userGuide_guideMenuStates_openPlayerKeepsItsTopicsUntilTheReturnToTheMenu() {
        show()
        press("Corner capture")

        env.data.snapshot.value = guideSnapshot(listOf(topicJson(9, "New topic")))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Corner capture").assertExists()
        composeRule.onNodeWithText("1 of 1").assertExists()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("New topic")).assertExists()
    }

    @Test
    fun userGuide_guideMenuStates_offlineWithRetry() {
        show(guideSnapshot(null, PartFailure.Offline))
        env.connectivity.isOnline.value = false
        composeRule.onNodeWithText("No internet connection").assertExists()

        press("Retry")

        composeRule.onNodeWithText("Still no internet connection. Check your connection and try again.").assertExists()
    }
}
