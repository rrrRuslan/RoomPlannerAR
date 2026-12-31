package com.roomplannerar.feature.consent

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class PrivacyScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<PrivacyAction>()

    private fun show(state: PrivacyUiState) {
        composeRule.setContent {
            RoomPlannerTheme { PrivacyScreen(state, actions::add) }
        }
    }

    private fun row() = composeRule.onNode(isToggleable())

    @Test
    fun analytics_consentCanBeChangedLater_theWholeRowIsOneSwitch() {
        show(PrivacyUiState(on = true))
        row()
            .assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        composeRule.onNodeWithText("Analytics and crash reports").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf(PrivacyAction.Switch(false), PrivacyAction.Back), actions)
    }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStored() {
        show(PrivacyUiState(on = false, failure = PrivacyFailure.StillOff))
        row().assertIsOff()
        composeRule
            .onNodeWithText("Your choice was not saved. Analytics and crash reports are still off.")
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun analytics_consentCanBeChangedLater_everythingIsReachableWithTheLargestFont() {
        RuntimeEnvironment.setFontScale(2f)
        show(PrivacyUiState(on = true))
        row().assertIsDisplayed()
        composeRule.onNodeWithText("When you turn this off", substring = true).performScrollTo().assertIsDisplayed()
    }
}
