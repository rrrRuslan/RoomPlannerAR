package com.roomplannerar.feature.catalog

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.roomplannerar.core.data.catalog.ReadyModel
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

private const val WAIT_MILLIS = 5_000L

/** The catalog as a whole: real view models and catalog classes, a canned server. */
private const val NO_SPACE = "Not enough storage space to download this model"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi") // Espresso input injection breaks on SDK 36+
class CatalogFlowTest {
    @get:Rule(order = 0)
    val folder = TemporaryFolder()

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var env: CatalogTestEnv? = null
    private val inserted = CopyOnWriteArrayList<ReadyModel>()
    private var closed = 0
    private val composed = ConcurrentHashMap<String, Int>()

    @After
    fun tearDown() {
        env?.close()
    }

    private fun env(create: () -> CatalogTestEnv = { CatalogTestEnv(folder.root) }) = create().also { env = it }

    private fun show(
        env: CatalogTestEnv,
        replacement: ReplacementRequest? = null,
    ): StateRestorationTester {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RoomPlannerTheme {
                CompositionLocalProvider(
                    LocalCardComposed provides { id -> composed.merge(id, 1, Int::plus) },
                ) {
                    CatalogHost(
                        target = { inserted += it },
                        replacement = replacement,
                        onClose = { closed++ },
                        catalogViewModel = { viewModel { env.catalogViewModel() } },
                        categoryViewModel = {
                            viewModel {
                                CategoryViewModel(
                                    createSavedStateHandle(),
                                    env.repository,
                                    env.downloads,
                                    env.catalogViewModel().images,
                                ).also { category = it }
                            }
                        },
                    )
                }
            }
        }
        return restoration
    }

    private lateinit var category: CategoryViewModel

    private fun waitFor(description: String) {
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tap(description: String) {
        waitFor(description)
        composeRule.onNodeWithContentDescription(description).performClick()
    }

    private fun openChairs() {
        tap("Chairs")
        waitFor("Oslo chair, download required")
    }

    /** `waitUntil` does not run what the download threads post to the main looper; `waitForIdle` does. */
    private fun awaitInsertion() {
        val end = System.currentTimeMillis() + WAIT_MILLIS
        while (inserted.isEmpty()) {
            check(System.currentTimeMillis() < end) { "nothing was inserted" }
            composeRule.waitForIdle()
            Thread.sleep(10)
        }
    }

    private fun back() = composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

    /** Gives a wrong second insertion the time to happen. */
    private fun settle() {
        Thread.sleep(200)
        composeRule.waitForIdle()
    }

    @Test
    fun modelCatalog_roomSelection_switchRoom() {
        show(env())
        waitFor("Kitchen")
        composeRule.onNodeWithContentDescription("Kitchen").assertIsSelected()
        tap("Bedroom")
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule.onAllNodesWithContentDescription("Chairs").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithContentDescription("Sofas").assertExists()
    }

    @Test
    fun modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_lockedRoomAndCategory() {
        show(env())
        waitFor("Home office, coming soon")
        composeRule.onNodeWithContentDescription("Home office, coming soon").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Islands, coming soon").assertIsNotEnabled().performClick()
        composeRule.onNodeWithText("Catalog").assertExists()
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_downloadedModelClosesTheCatalogAndIsInsertedOnce() {
        val env = env()
        env.store(101)
        show(env)
        tap("Chairs")
        tap("Oslo chair")
        awaitInsertion()
        settle()
        assertEquals(listOf(id(101)), inserted.map { it.model.id })
        assertEquals(1, closed)
    }

    @Test
    fun modelCatalog_catalogScreensAreAccessible_androidTalkBackDuringDownload() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        composeRule
            .onNodeWithContentDescription("Oslo chair, downloading")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0f, 0f..1f),
                ),
            )
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_rotationDuringDownloadInsertsOnce() {
        val env = env()
        env.hold(101)
        val restoration = show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        restoration.emulateSavedInstanceStateRestore()
        waitFor("Oslo chair, downloading")
        env.release(101)
        awaitInsertion()
        settle()
        assertEquals(1, inserted.size)
        assertEquals(1, closed)
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_readyInTheBackgroundWaitsForTheUser() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        env.release(101)
        Thread.sleep(300)
        assertTrue(inserted.isEmpty())
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitInsertion()
        settle()
        assertEquals(1, inserted.size)
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_userLeavesTheCategoryDuringDownload() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        back()
        waitFor("Chairs")
        env.release(101)
        tap("Chairs")
        waitFor("Oslo chair")
        settle()
        assertTrue(inserted.isEmpty())
        assertEquals(0, closed)
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_backWithoutSelectionClosesTheCatalog() {
        show(env())
        openChairs()
        composeRule.onNodeWithContentDescription("Back").performClick()
        tap("Back")
        composeRule.waitForIdle()
        assertEquals(1, closed)
        assertTrue(inserted.isEmpty())
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_offlineTapShowsTheMessage() {
        val env = env()
        show(env)
        openChairs()
        env.monitor.isOnline.value = false
        tap("Oslo chair, download required")
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule
                .onAllNodes(
                    SemanticsMatcher("offline message") { node ->
                        node.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().any {
                            it.text == "Internet connection is required to download this model"
                        }
                    },
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertTrue(inserted.isEmpty())
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_failedCardOffersRetry() {
        val env = env()
        env.failing["/model/101"] = 500
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, download failed")
        env.failing.clear()
        tap("Oslo chair, download failed")
        awaitInsertion()
    }

    @Test
    fun modelCatalog_categoryModelList_onlyTheCardsOnScreenAreBuilt() {
        val many = (1..MODELS).map { Item(200 + it) }
        show(env { CatalogTestEnv(folder.root, snapshot(many)) })
        tap("Chairs")
        waitFor("Model 201, download required")
        composeRule.waitForIdle()
        assertTrue("composed ${composed.size}", composed.size < MODELS / 2)
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_progressRecomposesItsCardOnly() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        waitFor("Bergen chair, download required")
        composeRule.waitForIdle()
        val before = composed.getValue(id(102))
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        env.release(101)
        awaitInsertion()
        assertEquals(before, composed.getValue(id(102)))
    }

    /** The system "Back" of the window of the sheet. */
    private fun backInSheet() =
        composeRule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }

    private fun waitForText(text: String) =
        composeRule.waitUntil(WAIT_MILLIS) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitGone(description: String) =
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isEmpty()
        }

    private fun openMaterial() {
        openChairs()
        tap("Filter")
        tap("Material, any")
        waitFor("leather")
    }

    @Test
    fun modelCatalog_tagFiltering_applyFromTheSheet() {
        show(env())
        openMaterial()
        composeRule.onNodeWithContentDescription("leather").performClick()
        composeRule.onNodeWithText("Save").performClick()
        waitFor("Material, 1 selected")
        composeRule.onNodeWithText("Show (1)").performClick()
        waitFor("Remove Material filter, leather")
        waitGone("Oslo chair, download required")
        composeRule.onNodeWithContentDescription("1 model shown").assertExists()

        tap("Remove Material filter, leather")
        waitFor("Oslo chair, download required")
        composeRule.onNodeWithContentDescription("2 models shown").assertExists()
    }

    @Test
    fun modelCatalog_tagFiltering_systemBackOnATypePageReturnsToTheMainPage() {
        show(env())
        openMaterial()
        composeRule.onNodeWithContentDescription("leather").performClick()
        backInSheet()
        waitFor("Material, any")
        backInSheet()
        waitGone("Material, any")
        composeRule.onNodeWithContentDescription("Remove Room filter, kitchen").assertExists()
        composeRule.onNodeWithContentDescription("Oslo chair, download required").assertExists()
    }

    @Test
    fun modelCatalog_tagFiltering_emptyResultOffersClearAll() {
        show(env())
        openMaterial()
        composeRule.onNodeWithContentDescription("wood").performClick()
        composeRule.onNodeWithText("Save").performClick()
        waitForText("Show (0)")
        composeRule.onNodeWithText("Show (0)").performClick()
        waitForText("There are no items here!")
        composeRule.onNodeWithText("Clear All").performClick()
        waitFor("Tromso chair, download required")
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_readyWithTheFilterOpenClosesTheCatalog() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")
        tap("Filter")
        waitFor("Material, any")
        env.release(101)
        awaitInsertion()
        settle()
        assertEquals(1, closed)
    }

    @Test
    fun modelCatalog_modelReplacementSelection_oneListAndBackReturnsToTheEditor() {
        show(env(), ReplacementRequest(CHAIRS, Surface.Floor))
        waitFor("Tromso chair, download required")
        composeRule.onNodeWithContentDescription("Remove Room filter, kitchen").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        assertEquals(1, closed)
        assertTrue(inserted.isEmpty())
    }

    private companion object {
        const val MODELS = 74
    }

    @Test
    fun modelCatalog_tagFiltering_scrimTapOnATypePageClosesTheSheet() {
        show(env())
        openMaterial()
        composeRule.onNodeWithContentDescription("leather").performClick()

        composeRule.onNodeWithContentDescription("Close sheet").performClick()

        waitGone("leather")
        waitGone("Material, any")
        composeRule.onNodeWithContentDescription("Remove Material filter, leather").assertDoesNotExist()
    }

    @Test
    fun modelCatalog_tagFiltering_swipeOnATypePageReturnsToTheMainPage() {
        show(env())
        openMaterial()

        composeRule.onNodeWithText("Material").performTouchInput { swipeDown(startY = top, endY = top + 1_500f) }

        waitFor("Material, any")
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_noSpaceIsSaidOnceTheSheetIsClosed() {
        val env = env()
        show(env)
        openChairs()
        tap("Filter")
        waitFor("Material, any")
        env.freeSpace = 0

        composeRule.runOnUiThread { category.onAction(CategoryAction.SelectModel(id(101))) }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText(NO_SPACE).assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Close sheet").performClick()
        waitForText(NO_SPACE)
    }
}
