package com.roomplannerar.feature.gallery

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val REFRESH_FAILED = "Could not refresh your designs."

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
class GalleryScreenInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<GalleryAction>()
    private var state by mutableStateOf<GalleryUiState>(testContent)

    private var tab by mutableStateOf(GalleryTab.Designs)

    private var launching by mutableStateOf(false)
    private val created = mutableListOf<GalleryItemKind>()

    private var checkingAr by mutableStateOf(false)

    private var grid by mutableStateOf(false)
    private var selected by mutableStateOf<ImmutableSet<String>?>(null)
    private var deletion by mutableStateOf(DeletionState())
    private var back: OnBackPressedDispatcher? = null
    private var view: View? = null

    private fun show(initial: GalleryUiState) {
        state = initial
        composeRule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            view = LocalView.current
            RoomPlannerTheme {
                GalleryScreen(
                    state,
                    onAction = actions::add,
                    formats = testFormats,
                    tab = tab,
                    launching = launching,
                    onCreate = { created += it },
                    checkingAr = checkingAr,
                    grid = grid,
                    selected = selected,
                    deletion = deletion,
                )
            }
        }
    }

    @Test
    fun gallery_galleryItemCard_cardContent() {
        show(testContent)

        composeRule
            .onNodeWithContentDescription("Kitchen, Saturday, December 12, 2026 at 3:05", substring = true)
            .assertExists()
        composeRule.onNodeWithText("Previous 7 Days").assertExists()
        composeRule.onNodeWithText("2 items").assertExists()
    }

    @Test
    fun gallery_galleryItemCard_longName() {
        show(testContent)

        val name =
            testContent.sections
                .last()
                .items
                .single()
                .name
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(name, substring = true))
        composeRule.onNodeWithContentDescription(name, substring = true).assertExists()
    }

    @Test
    fun gallery_emptyTabState_noDesigns() {
        show(GalleryUiState.Empty())

        composeRule.onNodeWithText("There are no designs here!").assertExists()
        composeRule.onNodeWithText("0 items").assertExists()
    }

    @Test
    fun gallery_contentLoading_loadingShowsOnePlaceholder() {
        composeRule.mainClock.autoAdvance = false
        show(GalleryUiState.Loading)

        composeRule.onNodeWithContentDescription("Loading").assertExists()
    }

    @Test
    fun gallery_contentLoading_storageCannotBeRead() {
        show(GalleryUiState.Error)

        composeRule.onNodeWithText("Could not load your designs.").assertExists()
        composeRule.onNodeWithText("Retry").performScrollTo().performClick()

        assertEquals(listOf<GalleryAction>(GalleryAction.Retry), actions)
    }

    @Test
    fun gallery_contentLoading_refreshFailsAfterContentWasShown() {
        show(testContent.copy(refreshFailure = 1))

        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertExists()
        composeRule.onNodeWithText(REFRESH_FAILED).assertExists()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<GalleryAction>(GalleryAction.Retry), actions)

        state = testContent.copy(refreshFailure = 2) // the retry failed too
        composeRule.onNodeWithText(REFRESH_FAILED).assertExists()

        state = testContent
        composeRule.onNodeWithText(REFRESH_FAILED).assertDoesNotExist()
    }

    @Test
    fun gallery_contentLoading_refreshFailureOfAnEmptyTabKeepsTheEmptyState() {
        show(GalleryUiState.Empty(refreshFailure = 1))

        composeRule.onNodeWithText("There are no designs here!").assertExists()
        composeRule.onNodeWithText(REFRESH_FAILED).performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertEquals(listOf<GalleryAction>(GalleryAction.RefreshErrorDismissed), actions)
    }

    @Test
    fun gallery_galleryAccessibility_refreshMessageCanBeDismissedWithoutAGesture() {
        show(testContent.copy(refreshFailure = 1))

        composeRule
            .onNodeWithText(REFRESH_FAILED)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .performSemanticsAction(SemanticsActions.Dismiss)
        composeRule.waitForIdle()

        assertEquals(listOf<GalleryAction>(GalleryAction.RefreshErrorDismissed), actions)
    }

    @Test
    fun gallery_designsAndScansTabs_switchingTabs() {
        show(testContent)
        composeRule.onNode(hasText("Designs") and isSelectable()).assertIsSelected()

        composeRule.onNode(hasText("Scans") and isSelectable()).performClick()
        assertEquals(listOf<GalleryAction>(GalleryAction.SelectTab(GalleryTab.Scans)), actions)

        tab = GalleryTab.Scans
        state = GalleryUiState.Empty()
        composeRule.onNode(hasText("Scans") and isSelectable()).assertIsSelected()
        composeRule.onNodeWithText("There are no scans here!").assertExists()
    }

    @Test
    fun gallery_designsAndScansTabs_everyTabKeepsItsScrollPosition() {
        val items = List(30) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
        val long = GalleryUiState.Content(persistentListOf(GallerySectionUi(DateGroup.Older, items)), items.size)
        show(long)
        composeRule
            .onNode(
                hasScrollToIndexAction(),
            ).performScrollToNode(hasContentDescription("Room 20, ", substring = true))

        tab = GalleryTab.Scans
        composeRule.onNodeWithText("30 items").assertIsDisplayed()

        tab = GalleryTab.Designs
        composeRule.onNodeWithContentDescription("Room 20, ", substring = true).assertIsDisplayed()

        composeRule.onNode(hasText("Designs") and isSelectable()).performClick()
        composeRule.onNodeWithText("30 items").assertIsDisplayed()
    }

    @Test
    fun gallery_createActionsOnTheMainScreen_menuOffersDesignAndScan() {
        show(testContent)

        listOf("Add new design", "Add new scan").forEach { item ->
            composeRule.onNodeWithContentDescription("Add new design or scan").performClick()
            composeRule.onNodeWithText(item).performClick()
        }
        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).performClick()

        assertEquals(listOf(GalleryItemKind.Design, GalleryItemKind.Scan), created)
        assertEquals(listOf(GalleryAction.Open), actions)
        composeRule.onNodeWithText("Add new design").assertDoesNotExist()
    }

    @Test
    fun gallery_createActionsOnTheMainScreen_nothingReactsWhileStarting() {
        composeRule.mainClock.autoAdvance = false // the spinner never stops
        launching = true
        show(testContent)

        composeRule.onNodeWithContentDescription("Starting").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertIsNotEnabled()
    }

    @Test
    fun deviceSupport_onDeviceArSupportDetection_arActionsAreLoading() {
        composeRule.mainClock.autoAdvance = false // the spinners never stop
        checkingAr = true
        show(testContent)

        composeRule.onNodeWithContentDescription("Checking AR support").assertIsNotEnabled()
        composeRule
            .onNodeWithContentDescription("Kitchen, ", substring = true)
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Checking AR support"))
    }

    /** What the screen shows does not depend on Depth API or the AR services: the profile is not passed to it. */
    @Test
    fun deviceSupport_scansModeAvailability_androidPhoneShowsBothTabs() {
        show(testContent)

        composeRule.onNode(hasText("Designs") and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText("Scans") and isSelectable()).assertIsDisplayed()
    }

    @Test
    fun deviceSupport_designsModeOnEverySupportedDevice_designsTabAndCreateAction() {
        show(GalleryUiState.Empty())

        composeRule.onNode(hasText("Designs") and isSelectable()).assertIsSelected()
        composeRule.onNodeWithContentDescription("Add new design or scan").performClick()
        composeRule.onNodeWithText("Add new design").assertIsDisplayed()
    }

    @Test
    fun gallery_galleryMainScreen_upperPartCollapsesWithTheListAndTheBannerFollows() {
        val inset = TopBannerInsetState()
        val items = List(30) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
        val long = GalleryUiState.Content(persistentListOf(GallerySectionUi(DateGroup.Older, items)), items.size)
        composeRule.setContent {
            CompositionLocalProvider(LocalTopBannerInset provides inset) {
                RoomPlannerTheme { GalleryScreen(long, onAction = actions::add, formats = testFormats) }
            }
        }
        composeRule.waitForIdle()
        assertEquals(160f, inset.inset.value, 1f) // action bar, large title, search, spacing under it

        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        assertEquals(112f, inset.inset.value, 1f)
        composeRule.onNode(hasText("Designs") and !isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText("Designs") and isSelectable()).performClick()
        composeRule.waitForIdle()
        assertEquals(160f, inset.inset.value, 1f)
    }

    @Test
    fun gallery_galleryMainScreen_guideButton() {
        show(GalleryUiState.Empty())

        composeRule.onNodeWithContentDescription("Open guide").performClick()

        assertEquals(listOf<GalleryAction>(GalleryAction.OpenGuide), actions)
    }

    @Test
    fun userGuide_guideEntryOnTheMainScreen_hiddenInSelectionMode() {
        selected = persistentSetOf()
        show(testContent)
        composeRule.onNodeWithContentDescription("Open guide").assertDoesNotExist()

        composeRule.runOnIdle { selected = null }

        composeRule.onNodeWithContentDescription("Open guide").assertExists()
    }

    @Test
    fun gallery_listAndGridViews_moreMenuSwitchesTheView() {
        show(testContent)

        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("View as Grid").performClick()
        assertEquals(listOf<GalleryAction>(GalleryAction.ToggleView), actions)

        grid = true
        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertHeightIsAtLeast(211.dp)
        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("View as List").assertExists()
    }

    @Test
    fun gallery_listAndGridViews_moreIsInactiveWithoutData() {
        show(GalleryUiState.Error)

        composeRule.onNodeWithContentDescription("More options").assertIsNotEnabled()
    }

    @Test
    fun gallery_searchByName_typingClearingAndCancel() {
        show(testContent)
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()

        composeRule.onNode(hasSetTextAction()).performTextInput("kit")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("a")
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("kit", "", "a", "").map(GalleryAction::SetQuery), actions)
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun gallery_searchByName_keyboardDoesNotCorrectTheQuery() {
        show(testContent)
        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.waitForIdle()
        val editor = EditorInfo()

        composeRule.runOnUiThread { assertNotNull(view!!.onCreateInputConnection(editor)) }

        assertEquals(0, editor.inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, editor.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun gallery_searchByName_matchingItemsCounter() {
        show(testContent.copy(itemCount = 3, matched = 2))

        composeRule.onNodeWithText("2/3 items matched your search").assertExists()
    }

    @Test
    fun gallery_searchByName_singleItemInTheTab() {
        show(testContent.copy(itemCount = 1, matched = 1))

        composeRule.onNodeWithText("1/1 item matched your search").assertExists()
    }

    @Test
    fun gallery_searchByName_noResults() {
        show(testContent.copy(sections = persistentListOf(), matched = 0))
        composeRule.onNodeWithText("No designs found").assertExists()
        composeRule.onNodeWithText("0/2 items matched your search").assertExists()

        tab = GalleryTab.Scans
        composeRule.onNodeWithText("No scans found").assertExists()
        composeRule.onNodeWithText("Please enter another search query").assertExists()
    }

    @Test
    fun gallery_searchByName_searchIsInactiveWithoutData() {
        show(GalleryUiState.Error)

        composeRule.onNodeWithText("Search").assertIsNotEnabled()
    }

    @Test
    fun gallery_searchByName_listDragHidesTheKeyboardAndBackClearsTheQuery() {
        show(testContent)
        composeRule.onNode(hasSetTextAction()).performTextInput("kit")
        composeRule.onNode(hasSetTextAction()).assertIsFocused()

        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
        composeRule.onNodeWithText("Cancel").assertExists()

        composeRule.runOnUiThread { back!!.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(GalleryAction.SetQuery(""), actions.last())
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun gallery_searchByName_backOnlyHidesAShownKeyboard() {
        show(testContent)
        composeRule.onNode(hasSetTextAction()).performTextInput("kit")

        keyboard(shown = true)
        assertFalse(back!!.hasEnabledCallbacks())

        keyboard(shown = false)
        composeRule.runOnUiThread { back!!.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(GalleryAction.SetQuery(""), actions.last())
    }

    @Test
    fun gallery_searchByName_newQueryGoesToTheStartOfTheList() {
        val inset = TopBannerInsetState()
        composeRule.setContent {
            CompositionLocalProvider(LocalTopBannerInset provides inset) {
                RoomPlannerTheme { GalleryScreen(longContent, onAction = actions::add, formats = testFormats) }
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        composeRule.onNodeWithText("30 items").assertIsNotDisplayed()

        composeRule.onNode(hasSetTextAction()).performTextInput("room")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("30 items").assertIsDisplayed()
        assertEquals(112f, inset.inset.value, 1f) // still collapsed
    }

    @Test
    fun gallery_searchByName_returningWithAQueryKeepsTheScrollPosition() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RoomPlannerTheme {
                GalleryScreen(longContent, onAction = actions::add, formats = testFormats, query = "room")
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("Room 20, ", true))

        restoration.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithContentDescription("Room 20, ", substring = true).assertIsDisplayed()
    }

    private val longContent: GalleryUiState.Content
        get() {
            val items = List(30) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
            return GalleryUiState.Content(
                persistentListOf(GallerySectionUi(DateGroup.Older, items)),
                items.size,
            )
        }

    private fun keyboard(shown: Boolean) {
        val ime = WindowInsetsCompat.Type.ime()
        composeRule.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                view!!,
                WindowInsetsCompat
                    .Builder()
                    .setVisible(ime, shown)
                    .setInsets(ime, Insets.of(0, 0, 0, if (shown) KEYBOARD_PX else 0))
                    .build(),
            )
        }
        composeRule.waitForIdle()
    }

    @Test
    fun gallery_galleryAccessibility_searchCounterIsReadOutAfterAPause() {
        composeRule.mainClock.autoAdvance = false
        show(testContent.copy(itemCount = 3, matched = 2))
        composeRule.mainClock.advanceTimeByFrame()
        // Before the pause: the visible text only, and nothing is announced.
        assertCounterNotAnnounced("2/3 items matched your search")

        composeRule.mainClock.advanceTimeBy(600)
        composeRule
            .onNodeWithContentDescription("2/3 items matched your search")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))

        change(testContent.copy(itemCount = 3)) // the query is cleared
        assertCounterNotAnnounced("3 items")
        change(testContent.copy(itemCount = 3, matched = 1))
        assertCounterNotAnnounced("1/3 items matched your search")
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithContentDescription("1/3 items matched your search").assertExists()
    }

    /** Shows another state while the test clock is stopped. */
    private fun change(next: GalleryUiState) {
        composeRule.runOnUiThread {
            state = next
            Snapshot.sendApplyNotifications()
        }
        repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.waitForIdle()
    }

    private fun assertCounterNotAnnounced(visible: String) {
        composeRule
            .onNodeWithText(visible)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }

    @Test
    fun gallery_selectionMode_selectItemsFromTheMenu() {
        show(testContent)

        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("Select Items").performClick()

        assertEquals(listOf<GalleryAction>(SelectionAction.Start), actions)
    }

    @Test
    fun gallery_selectionMode_cardsToggleAndTheRestIsUnavailable() {
        selected = persistentSetOf()
        show(testContent)
        composeRule.onNodeWithText("Delete All").assertExists()
        composeRule.onNodeWithText("Designs", useUnmergedTree = true).assertExists() // the title only
        composeRule.onNodeWithText("Scans").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add new design or scan").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Open guide").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("More options").assertDoesNotExist()
        composeRule.onNodeWithText("Search").assertIsNotEnabled()

        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertIsOff().performClick()
        assertEquals(listOf<GalleryAction>(SelectionAction.Toggle("1")), actions)

        selected = persistentSetOf("1")
        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertIsOn()
        composeRule.onNodeWithText("1 item selected").assertExists()
        composeRule.onNodeWithText("Delete").assertExists()
    }

    @Test
    fun gallery_selectionMode_doneAndBackLeave() {
        selected = persistentSetOf("1")
        show(testContent)

        composeRule.onNodeWithText("Done").performClick()
        composeRule.runOnUiThread { back!!.onBackPressed() }

        assertEquals(listOf<GalleryAction>(SelectionAction.End, SelectionAction.End), actions)
    }

    @Test
    fun gallery_galleryAccessibility_counterTakesTheFocusAfterADeletion() {
        show(testContent)

        deletion = DeletionState(finished = true)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("2 items").assertIsFocused()
        assertEquals(listOf<GalleryAction>(DeletionAction.CounterFocused), actions)
    }

    @Test
    fun gallery_galleryAccessibility_bottomBarIsReadLast() {
        show(testContent)

        composeRule
            .onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f) and
                    hasAnyDescendant(hasText("Scans")),
            ).assertExists()
    }

    @Test
    fun gallery_galleryAccessibility_touchTargets() {
        show(testContent)

        listOf("Open guide", "More options", "Add new design or scan").forEach {
            composeRule.onNodeWithContentDescription(it).assertTouchHeightIsEqualOrMore()
        }
        composeRule.onNodeWithText("Scans").assertTouchHeightIsEqualOrMore()
        composeRule.onNode(hasSetTextAction()).performTextInput("kit")
        composeRule.onNodeWithText("Cancel").assertTouchHeightIsEqualOrMore()
        composeRule.onNodeWithContentDescription("Clear search").assertTouchHeightIsEqualOrMore()

        selected = persistentSetOf()
        composeRule.onNodeWithText("Done").assertTouchHeightIsEqualOrMore()
        composeRule.onNodeWithText("Delete All").assertTouchHeightIsEqualOrMore()
    }

    private fun SemanticsNodeInteraction.assertTouchHeightIsEqualOrMore() {
        assertTouchHeightIsEqualTo(maxOf(48.dp, getUnclippedBoundsInRoot().height))
    }

    @Test
    fun gallery_galleryMainScreen_bannerInsetIsNotZeroBeforeTheUpperPartIsMeasured() {
        val inset = TopBannerInsetState()
        composeRule.setContent {
            CompositionLocalProvider(LocalTopBannerInset provides inset) {
                PublishTopBannerInset(56.dp)
                HeaderBannerInset(remember { mutableIntStateOf(0) })
            }
        }
        composeRule.waitForIdle()

        assertEquals(56.dp, inset.inset)
    }

    @Test
    fun gallery_contentLoading_refreshMessageCanBeSwipedAwayAgainAfterANewFailure() {
        show(testContent.copy(refreshFailure = 1))
        composeRule.onNodeWithText(REFRESH_FAILED).performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        state = testContent // a later read succeeded
        composeRule.onNodeWithText(REFRESH_FAILED).assertDoesNotExist()
        state = testContent.copy(refreshFailure = 2)
        composeRule.onNodeWithText(REFRESH_FAILED).performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertEquals(List(2) { GalleryAction.RefreshErrorDismissed }, actions.toList<GalleryAction>())
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun localization_LocaleAwareNumberFormatting_galleryCounterFollowsTheRegion() {
        state = testContent.copy(itemCount = 1_000)
        composeRule.setContent { RoomPlannerTheme { GalleryScreen(state, onAction = {}) } }

        composeRule.onNodeWithText("1.000 items").assertExists()
    }

    private companion object {
        const val KEYBOARD_PX = 100
    }
}
