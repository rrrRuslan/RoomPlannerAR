package com.roomplannerar.feature.guide

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The "Privacy" section of the guide menu and the way to its screen and back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class GuidePrivacyTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private var env: GuideTestEnv? = null

    @After
    fun close() {
        env?.close()
    }

    /** The section title and the row have the same word. */
    private fun row() = composeRule.onAllNodesWithText("Privacy")[1]

    @Test
    fun analytics_consentCanBeChangedLater_privacyIsReachableWithoutGuideContent() {
        var state by mutableStateOf<GuideUiState>(GuideUiState.Starting)
        val actions = mutableListOf<GuideAction>()
        composeRule.setContent { RoomPlannerTheme { GuideScreen(state, actions::add) } }
        val states =
            listOf(
                GuideUiState.Starting,
                GuideUiState.Loading,
                GuideUiState.Empty,
                GuideUiState.Offline(),
                GuideUiState.Offline(stillOffline = true),
                GuideUiState.Error,
                GuideUiState.Content(persistentListOf()),
            )
        states.forEach {
            state = it
            composeRule.waitForIdle()
            composeRule
                .onAllNodesWithText("Privacy")[0]
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            row().assertIsDisplayed().assertHasClickAction().performClick()
        }
        assertEquals(List(states.size) { GuideAction.OpenPrivacy }, actions)
    }

    private val sevenTopics =
        GuideUiState.Content(
            persistentListOf(
                SectionUi(
                    GuideSection.Designs,
                    persistentListOf(
                        *(1..7).map { TopicUi("$it", "Topic number $it") }.toTypedArray(),
                    ),
                ),
            ),
        )

    private fun opensAtTheTopAfter(before: GuideUiState) {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        var state by mutableStateOf(before)
        composeRule.setContent { RoomPlannerTheme { GuideScreen(state, {}) } }
        composeRule.waitForIdle()
        state = sevenTopics
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Designs").assertIsDisplayed()
        composeRule.onNodeWithText("Topic number 1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun userGuide_guideMenuSections_theMenuOpensAtTheTopWhenTheContentArrives() =
        opensAtTheTopAfter(GuideUiState.Starting)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun userGuide_guideMenuStates_theContentAfterLoadingOpensAtTheTop() = opensAtTheTopAfter(GuideUiState.Loading)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun userGuide_guideMenuStates_theContentAfterOfflineOpensAtTheTop() = opensAtTheTopAfter(GuideUiState.Offline())

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun userGuide_guideMenuStates_theContentAfterAnErrorOpensAtTheTop() = opensAtTheTopAfter(GuideUiState.Error)

    @Test
    fun userGuide_guideMenuStates_theFocusStaysOnPrivacyWhenTheContentArrives() {
        var state by mutableStateOf<GuideUiState>(GuideUiState.Offline())
        composeRule.setContent { RoomPlannerTheme { GuideScreen(state, {}) } }
        row().performSemanticsAction(SemanticsActions.RequestFocus)
        row().assertIsFocused()
        state = sevenTopics
        composeRule.waitForIdle()
        row().assertIsFocused()
    }

    @Test
    fun analytics_consentCanBeChangedLater_theRowOpensPrivacyAndBackReturnsToTheMenu() {
        val guide = GuideTestEnv(folder.root).also { env = it }
        val viewModel = guide.viewModel()
        var close: () -> Unit = {}
        composeRule.setContent {
            RoomPlannerTheme {
                GuideHost(
                    onClose = {},
                    viewModel = viewModel,
                    privacy = { onBack, _ ->
                        close = onBack
                        Text("the privacy screen")
                    },
                ) { id -> guide.playerViewModel(id) }
            }
        }
        row().performClick()
        composeRule.onNodeWithText("the privacy screen").assertIsDisplayed()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("User Guide").assertIsDisplayed()

        row().performClick()
        composeRule.runOnUiThread { close() }
        composeRule.onNodeWithText("User Guide").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun userGuide_guideScreensAreAccessible_privacyIsReachedByScrollingUnderAState() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        composeRule.setContent { RoomPlannerTheme { GuideScreen(GuideUiState.Offline(), {}) } }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        row().assertIsDisplayed()
    }
}
