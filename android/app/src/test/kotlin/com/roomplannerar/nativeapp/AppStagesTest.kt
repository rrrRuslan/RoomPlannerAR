package com.roomplannerar.nativeapp

import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.data.launch.StartFlow
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.consent.ConsentScreen
import com.roomplannerar.feature.consent.ConsentUiState
import com.roomplannerar.feature.launch.ForcedUpdateGateContent
import com.roomplannerar.nativeapp.navigation.AppStages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Parts = listOf("launch screens", "consent request", "onboarding", "main screen")
private val Request = PostLaunchTarget.Consent(PostLaunchTarget.Onboarding)
private const val SECOND_TAP = 100L
private const val SETTLED = 1_000L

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

    /** Full-screen buttons: wherever the second tap of a double tap lands, it is on the next stage's button. */
    private fun doubleTap() {
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.mainClock.advanceTimeBy(SECOND_TAP)
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.mainClock.autoAdvance = true
        composeRule.mainClock.advanceTimeBy(SETTLED)
    }

    @Composable
    private fun Button(
        text: String,
        onClick: () -> Unit,
    ) {
        Box(Modifier.fillMaxSize().clickable(onClick = onClick)) { Text(text) }
    }

    private var passed = 0

    private fun stages() {
        composeRule.setContent {
            val stage by flow.stage.collectAsState()
            AppStages(
                stage = stage,
                launch = { Button(Parts[0]) { flow.onLaunchFinished(Request) } },
                consent = { Button(Parts[1], flow::onConsentAnswered) },
                onboarding = { Button(Parts[2]) { passed++ } },
                home = {},
            )
        }
        composeRule.mainClock.advanceTimeBy(SETTLED)
    }

    @Test
    fun analytics_consentBeforeDataCollection_aDoubleTapOnTheLaunchContinueDoesNotAnswer() {
        stages()
        doubleTap()
        assertEquals(Request, flow.stage.value)
    }

    @Test
    fun analytics_consentBeforeDataCollection_aDoubleTapOnAnAnswerDoesNotPressTheNextStage() {
        flow.onLaunchFinished(Request)
        stages()
        doubleTap()
        assertEquals(PostLaunchTarget.Onboarding, flow.stage.value)
        assertEquals(0, passed)
    }

    @Test
    fun analytics_consentBeforeDataCollection_aDoubleTapWithAnimationsOffDoesNotAnswer() {
        Settings.Global.putFloat(
            composeRule.activity.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        stages()
        doubleTap()
        assertEquals(Request, flow.stage.value)
    }

    @Test
    fun analytics_consentBeforeDataCollection_theSaveFailureDialogStaysUnderAForcedUpdate() {
        var blocking by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, onUpdate = {}, snackbar = SnackbarHostState()) {
                    ConsentScreen(ConsentUiState(saveFailed = true), onAction = {})
                }
            }
        }
        composeRule.onNodeWithText("Choice not saved").assertIsDisplayed()
        blocking = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Choice not saved").assertDoesNotExist()
        composeRule.onNodeWithText("Update required").assertIsDisplayed()
        blocking = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Choice not saved").assertIsDisplayed()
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
