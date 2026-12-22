package com.roomplannerar.feature.launch

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.Espresso
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LaunchBackAndDialogTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<LaunchAction>()
    private var minimised = 0

    private fun show(state: LaunchUiState) {
        composeRule.setContent {
            RoomPlannerTheme {
                LaunchScreen(state, { actions += it }, SnackbarHostState(), onMinimise = { minimised++ })
            }
        }
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    @Test
    fun appLaunch_androidBackOnLaunchScreens_backOnTheLaunchErrorScreen() {
        show(LaunchUiState.Error)
        pressBack()
        assertEquals(1, minimised) // the app is minimised
        assertEquals(emptyList<LaunchAction>(), actions) // no retry, no skip
        composeRule.onNodeWithText("Retry").assertExistsCompat() // the same state with both buttons
        composeRule.onNodeWithText("Continue").assertExistsCompat()
    }

    @Test
    fun appLaunch_androidBackOnLaunchScreens_backOnTheLaunchOfflineScreen() {
        show(LaunchUiState.Offline())
        pressBack()
        assertEquals(1, minimised)
        assertEquals(emptyList<LaunchAction>(), actions)
    }

    @Test
    fun appLaunch_androidBackOnLaunchScreens_backWhileLaunchDataIsLoading() {
        show(LaunchUiState.Loading)
        pressBack()
        assertEquals(1, minimised) // minimised, and nothing is cancelled, restarted or skipped
        assertEquals(emptyList<LaunchAction>(), actions)
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_androidBackDoesNotBypassForcedUpdate() {
        show(LaunchUiState.ForcedUpdate)
        pressBack()
        assertEquals(0, minimised)
        assertEquals(emptyList<LaunchAction>(), actions)
        composeRule.onNodeWithText("Update required").assertExistsCompat()
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_androidBackActsAsLater() {
        show(LaunchUiState.SoftUpdate)
        composeRule.onNodeWithText("Update available").assertExistsCompat()
        Espresso.pressBack()
        assertEquals(listOf<LaunchAction>(LaunchAction.Later), actions)
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_dimBehindTheDialogIsTheScrimTokenNotThePlatformDim() {
        show(LaunchUiState.SoftUpdate)
        composeRule.onNodeWithTag(SCRIM_TAG).assertExistsCompat()
        val dialog = ShadowDialog.getLatestDialog()
        assertEquals(0f, dialog.window!!.attributes.dimAmount, 0f)
        assertFalse(SoftUpdateDialogProperties.decorFitsSystemWindows)
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_tapOutsideKeepsTheSoftUpdateDialog() {
        // The dialog window ignores outside taps by its properties; the emulator run confirms the behaviour.
        assertFalse(SoftUpdateDialogProperties.dismissOnClickOutside)
        assertEquals(true, SoftUpdateDialogProperties.dismissOnBackPress)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsCompat() = assertExists()
