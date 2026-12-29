package com.roomplannerar.nativeapp

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.data.launch.StartFlow
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.consent.ConsentScreen
import com.roomplannerar.feature.consent.ConsentUiState
import com.roomplannerar.feature.launch.ForcedUpdateGateContent
import com.roomplannerar.nativeapp.navigation.AppStages
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Parts = listOf("launch screens", "consent request", "onboarding", "main screen")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class AppStagesTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val flow = StartFlow()

    private fun show() {
        composeRule.setContent {
            val stage by flow.stage.collectAsState()
            AppStages(
                stage = stage,
                launch = { Text(Parts[0]) },
                consent = { Text(Parts[1]) },
                onboarding = { Text(Parts[2]) },
                home = { Text(Parts[3]) },
            )
        }
    }

    private fun assertOnly(part: String) {
        composeRule.waitForIdle()
        composeRule.onNodeWithText(part).assertIsDisplayed()
        (Parts - part).forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun appLaunch_launchRouting_firstLaunchRoutesToOnboarding() {
        show()
        assertOnly("launch screens")
        flow.onLaunchFinished(PostLaunchTarget.Consent(PostLaunchTarget.Onboarding))
        assertOnly("consent request")
        flow.onConsentAnswered()
        assertOnly("onboarding")
        flow.onOnboardingFinished()
        assertOnly("main screen")
    }

    @Test
    fun appLaunch_launchRouting_backFromMainDoesNotReturnToLaunchScreens() {
        show()
        flow.onLaunchFinished(PostLaunchTarget.Home)
        assertOnly("main screen")
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        // Nothing is under the main screen: "Back" leaves the app.
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_coversTheConsentRequest() {
        var blocking by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, onUpdate = {}, snackbar = SnackbarHostState()) {
                    ConsentScreen(ConsentUiState(), onAction = {})
                }
            }
        }
        composeRule.onNodeWithText("Allow").assertIsDisplayed()
        blocking = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Allow").assertDoesNotExist()
        composeRule.onNodeWithText("Update required").assertIsDisplayed()
    }
}
