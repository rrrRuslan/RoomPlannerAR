package com.roomplannerar.feature.guide

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.roomplannerar.core.data.images.ImageState
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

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

    private fun show(snapshot: LaunchSnapshot = guideSnapshot(), online: Boolean = true) {
        env = GuideTestEnv(folder.root, snapshot)
        env.connectivity.isOnline.value = online
        val viewModel = env.viewModel()
        composeRule.setContent {
            RoomPlannerTheme {
                GuideHost(
                    onClose = { closed++ },
                    viewModel = viewModel,
                ) { id -> remember(id) { env.playerViewModel(id) } }
            }
        }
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
        show(guideSnapshot(), online = false)
        composeRule.onNodeWithText("Placing your first model").assertExists()
    }

    @Test
    fun userGuide_guideMenuSections_onlyScanTopics() {
        show(guideSnapshot(listOf(topicJson(3, "Corner capture", section = "scans"))))
        composeRule.onNodeWithText("Scans").assertExists()
        composeRule.onNodeWithText("Designs").assertDoesNotExist()
        composeRule.onNodeWithText("Corner capture").assertExists()
    }

    /** The process dies with a topic open; the new one has a new view model, which [change] sets up. */
    private fun restoreOnTopic(
        title: String,
        change: () -> Unit,
    ) {
        env = GuideTestEnv(folder.root, guideSnapshot())
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            RoomPlannerTheme {
                GuideHost(onClose = { closed++ }, viewModel = remember { env.viewModel() }) { id ->
                    remember(id) { env.playerViewModel(id) }
                }
            }
        }
        press(title)
        change()
        tester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
    }

    @Test
    fun userGuide_guidePlayerNavigation_restoredOnAScansTopicWhileTheProfileIsNotRead() {
        restoreOnTopic("Corner capture") { env.profileGate = CompletableDeferred() }
        composeRule.onNodeWithText("Corner capture").assertExists()
        composeRule.onNodeWithContentDescription("1 of 1").assertExists()
    }

    private fun restoreWithout(snapshot: LaunchSnapshot) {
        restoreOnTopic("Placing your first model") { env.data.snapshot.value = snapshot }
        composeRule.onNodeWithText("User Guide").assertExists()
        composeRule.onNodeWithContentDescription("1 of 2").assertDoesNotExist()
    }

    @Test
    fun userGuide_guidePlayerNavigation_restoredWithAnEmptyGuideReturnsToTheMenu() {
        restoreWithout(guideSnapshot(emptyList()))
        composeRule.onNodeWithText("No guide topics yet").assertExists()
    }

    @Test
    fun userGuide_guidePlayerNavigation_restoredAfterAServerErrorReturnsToTheMenu() {
        restoreWithout(guideSnapshot(null))
        composeRule.onNodeWithText("Something went wrong").assertExists()
    }

    @Test
    fun userGuide_guidePlayerNavigation_restoredOfflineReturnsToTheMenu() {
        restoreWithout(guideSnapshot(null, PartFailure.Offline))
        composeRule.onNodeWithText("No internet connection").assertExists()
    }

    @Test
    fun userGuide_guideMenuStates_iconIsGoneWhenItsAddressChangesOrGoes() {
        val icon = File(folder.root, "icon.png")
        Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).let { bitmap ->
            icon.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val source =
            object : IconSource {
                override fun observe(url: String) =
                    flowOf(if (url == "first") ImageState.Ready(icon) else ImageState.Unavailable)

                override fun discard(url: String) = Unit
            }
        env = GuideTestEnv(folder.root)
        var url by mutableStateOf<String?>("first")
        composeRule.setContent {
            CompositionLocalProvider(LocalIconLoader provides IconLoader(source, Dispatchers.Unconfined)) {
                TopicIcon(url)
            }
        }
        composeRule.onNodeWithTag(TOPIC_ICON_TAG).assertExists()

        url = "second"
        composeRule.onNodeWithTag(TOPIC_ICON_TAG).assertDoesNotExist()
        url = "first"
        composeRule.onNodeWithTag(TOPIC_ICON_TAG).assertExists()
        url = null
        composeRule.onNodeWithTag(TOPIC_ICON_TAG).assertDoesNotExist()
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE) // the legacy one decodes anything
    @Test
    fun userGuide_guideMenuStates_anIconThatDoesNotDecodeIsDownloadedAgainOnce() =
        runBlocking {
            val junk = File(folder.root, "junk.png").apply { writeText("not a picture") }
            var discarded = 0
            val loader =
                IconLoader(
                    object : IconSource {
                        override fun observe(url: String) = flowOf(ImageState.Ready(junk))

                        override fun discard(url: String) {
                            discarded++
                        }
                    },
                    Dispatchers.Unconfined,
                )
            env = GuideTestEnv(folder.root)
            loader.decode("icon", junk, 24)
            assertEquals(false, loader.isBroken("icon"))
            loader.decode("icon", junk, 24)
            assertEquals(true, loader.isBroken("icon"))
            assertEquals(2, discarded)
        }

    @Test
    fun userGuide_guidePlayerNavigation_openATopicAndBackToTheMenu() {
        show()
        press("Saving and restoring a design")
        composeRule.onNodeWithContentDescription("2 of 2").assertExists()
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
        composeRule.onNodeWithContentDescription("1 of 1").assertExists()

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
