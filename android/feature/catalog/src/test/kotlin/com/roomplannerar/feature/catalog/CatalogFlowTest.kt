package com.roomplannerar.feature.catalog

import android.view.accessibility.AccessibilityManager
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

private const val WAIT_MILLIS = 5_000L

private const val NO_SPACE = "Not enough storage space to download this model"

/** The catalog as a whole: real view models and catalog classes, a canned server. */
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
        composeRule.onNode(said("1 model shown")).assertExists()

        tap("Remove Material filter, leather")
        waitFor("Oslo chair, download required")
        composeRule.onNode(said("2 models shown")).assertExists()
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
        // The sheet is a window of its own: it must not stay over the screen that follows.
        composeRule.onNodeWithContentDescription("Material, any").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Close sheet").assertDoesNotExist()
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
        const val LAST_ROW = 9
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

    /** What the screen reader hears with the title. */
    private fun said(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)

    private fun touchExploration() {
        val accessibility = composeRule.activity.getSystemService(AccessibilityManager::class.java)
        shadowOf(accessibility).setTouchExplorationEnabled(true)
    }

    private fun waitFocused(description: String) =
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule
                .onAllNodes(hasContentDescription(description) and isFocused())
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

    @Test
    fun modelCatalog_catalogScreensAreAccessible_focusReturnsAfterTheSheetATypePageAndACategory() {
        // As on a phone: in touch mode a clickable node takes no focus by itself.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        show(env())
        touchExploration()
        openChairs()
        tap("Filter")
        tap("Material, any")
        waitFor("leather")
        composeRule.onNodeWithText("Back").performClick()
        waitFocused("Material, any")
        composeRule.onNodeWithText("Back").performClick()
        waitGone("Material, any")
        waitFocused("Filter")
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitFocused("Chairs")
    }

    /** 200 is out of the room filter and first in the data; 201 to 230 pass it, every second one is leather. */
    private fun longList() =
        listOf(Item(200, tags = listOf(TAG_BEDROOM))) +
            (201..230).map { Item(it, tags = if (it % 2 == 0) listOf(TAG_KITCHEN, LEATHER) else listOf(TAG_KITCHEN)) }

    private fun card(number: Int) = "Model $number, download required"

    private fun openLongList(): CatalogTestEnv {
        val env = CatalogTestEnv(folder.root, snapshot(longList())).also { this.env = it }
        show(env)
        tap("Chairs")
        waitFor(card(201))
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(LAST_ROW)
        waitFor(card(230))
        return env
    }

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_removingAChipStartsTheGridFromTheTop() {
        openLongList()

        tap("Remove Room filter, kitchen")

        waitFor(card(200))
        composeRule.onNodeWithContentDescription(card(200)).assertIsDisplayed()
    }

    @Test
    fun modelCatalog_tagFiltering_showingTheResultsStartsTheGridFromTheTop() {
        openLongList()
        tap("Filter")
        tap("Room, 1 selected")
        tap("bedroom")
        composeRule.onNodeWithText("Save").performClick()
        waitFor("Room, 2 selected")

        composeRule.onNodeWithText("Show (31)").performClick()

        waitFor(card(200))
        composeRule.onNodeWithContentDescription(card(200)).assertIsDisplayed()
    }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_newDataKeepsTheFilterTheDraftAndThePosition() {
        val env = openLongList()
        tap("Filter")
        tap("Material, any")
        tap("leather")
        composeRule.onNodeWithText("Save").performClick()
        waitForText("Show (15)")

        env.data.snapshot.value = snapshot(longList() + Item(231, tags = listOf(TAG_KITCHEN, LEATHER)))

        waitForText("Show (16)")
        composeRule.onNodeWithContentDescription("Material, 1 selected").assertExists()
        composeRule.onNodeWithText("Back").performClick()
        waitGone("Material, 1 selected")
        composeRule.onNodeWithContentDescription("Remove Room filter, kitchen").assertExists()
        composeRule.onNodeWithContentDescription("Remove Material filter, leather").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(card(230)).assertIsDisplayed()
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_readerActionRetriesTheDownload() {
        val env = env()
        env.failing["/model/101"] = 500
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, download failed")
        composeRule.onNode(said("Oslo chair, download failed")).assertExists()
        env.failing.clear()
        env.hold(101)

        composeRule
            .onNodeWithContentDescription("Oslo chair, download failed")
            .assert(SemanticsMatcher("retry") { it.config[SemanticsActions.OnClick].label == "Retry download" })
            .performSemanticsAction(SemanticsActions.OnClick)

        waitFor("Oslo chair, downloading")
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_cancelledPredictiveBackKeepsTheCategory() {
        val env = env()
        env.hold(101)
        show(env)
        openChairs()
        tap("Oslo chair, download required")
        waitFor("Oslo chair, downloading")

        composeRule.runOnUiThread {
            val dispatcher = composeRule.activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(100f, 0f, 0.5f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackCancelled()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Oslo chair, downloading").assertExists()
        assertEquals(0, closed)
        // The list is still open: the model is inserted when it is ready.
        env.release(101)
        awaitInsertion()
        assertEquals(listOf(id(101)), inserted.map { it.model.id })
    }

    @Test
    fun modelCatalog_tagFiltering_tapsWhileTheSheetSlidesAwayDoNothing() {
        show(env())
        openMaterial()
        composeRule.onNodeWithContentDescription("leather").performClick()
        composeRule.onNodeWithText("Save").performClick()
        waitForText("Show (1)")
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithText("Show (1)").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        // Still on the screen: it slides.
        composeRule.onNodeWithText("Back").performClick()
        composeRule.mainClock.autoAdvance = true

        waitFor("Remove Material filter, leather")
        waitGone("Material, 1 selected")
    }
}
