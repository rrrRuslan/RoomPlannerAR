package com.roomplannerar.feature.consent

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.roomplannerar.core.data.consent.ConsentRecord
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.consent.ConsentStatus
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class ConsentScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<ConsentAction>()

    private fun show(state: ConsentUiState = ConsentUiState()) {
        composeRule.setContent { RoomPlannerTheme { ConsentScreen(state, actions::add) } }
    }

    private fun bounds(text: String) = composeRule.onNodeWithText(text).getUnclippedBoundsInRoot()

    @Test
    fun analytics_consentBeforeDataCollection_twoEqualActionsNothingPreselected() {
        show()
        val allow = bounds("Allow")
        val deny = bounds("Don't allow")
        assertEquals(allow.width, deny.width)
        assertEquals(allow.height, deny.height)
        assert(deny.top > allow.bottom)
        listOf("Allow", "Don't allow").forEach {
            composeRule
                .onNodeWithText(it)
                .assertHasClickAction()
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ToggleableState))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, false))
        }
        composeRule.onNodeWithText("Don't allow").performClick()
        composeRule.onNodeWithText("Allow").performClick()
        assertEquals(listOf(ConsentAction.Deny, ConsentAction.Allow), actions)
    }

    @Test
    fun analytics_consentBeforeDataCollection_answerCannotBeStored() {
        show(ConsentUiState(saveFailed = true))
        composeRule.onNodeWithText("Choice not saved").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()
        assertEquals(listOf(ConsentAction.ContinueAfterFailure), actions)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun analytics_consentBeforeDataCollection_everythingIsReachableWithTheLargestFont() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        // The actions stay at the bottom; the texts above them scroll.
        listOf("Allow", "Don't allow").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText("You can change this", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun analytics_consentBeforeDataCollection_androidBackOnTheConsentRequest() {
        val consent =
            mockk<ConsentRepository> {
                every { status } returns MutableStateFlow(ConsentStatus(ConsentRecord()))
            }
        val viewModel = ConsentViewModel(consent)
        composeRule.setContent { RoomPlannerTheme { ConsentRoute(onDone = {}, viewModel = viewModel) } }
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        // Sent to the background, not closed and not answered (an answer would call the repository, which has none).
        assert(!composeRule.activity.isFinishing)
        assertEquals(ConsentUiState(), viewModel.uiState.value)
        composeRule.onNodeWithText("Allow").assertIsDisplayed()
    }
}
