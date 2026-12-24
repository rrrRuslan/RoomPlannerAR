package com.roomplannerar.feature.gallery

import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every screen state in Light, Dark and with the largest font.
 * Baselines: `./gradlew recordRoborazziDebug`, check: `verifyRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
class GalleryScreenScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(
        name: String,
        state: GalleryUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
        tab: GalleryTab = GalleryTab.Designs,
        checkingAr: Boolean = false,
        grid: Boolean = false,
        query: String = "",
        selected: ImmutableSet<String>? = null,
        launching: Boolean = false,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false // freeze the skeleton pulse
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                Surface {
                    GalleryScreen(
                        state,
                        onAction = {},
                        formats = testFormats,
                        tab = tab,
                        checkingAr = checkingAr,
                        grid = grid,
                        query = query,
                        selected = selected,
                        launching = launching,
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS) // preview decoding and the snackbar entrance
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    private fun light(
        name: String,
        state: GalleryUiState,
    ) = snapshot(name, state)

    private fun dark(
        name: String,
        state: GalleryUiState,
    ) = snapshot("${name}_dark", state, dark = true)

    private fun largeFont(
        name: String,
        state: GalleryUiState,
    ) = snapshot("${name}_font", state, fontScale = 2f)

    @Test
    fun gallery_contentLoading_loading() = light("gallery_loading", GalleryUiState.Loading)

    @Test
    fun gallery_contentLoading_loadingDark() = dark("gallery_loading", GalleryUiState.Loading)

    @Test
    fun gallery_galleryAccessibility_loadingLargestFont() = largeFont("gallery_loading", GalleryUiState.Loading)

    @Test
    fun gallery_emptyTabState_noDesigns() = light("gallery_empty", GalleryUiState.Empty())

    @Test
    fun gallery_emptyTabState_noDesignsDark() = dark("gallery_empty", GalleryUiState.Empty())

    @Test
    fun gallery_galleryAccessibility_emptyLargestFont() = largeFont("gallery_empty", GalleryUiState.Empty())

    @Test
    fun gallery_galleryItemCard_content() = light("gallery_content", testContent)

    @Test
    fun gallery_galleryItemCard_contentDark() = dark("gallery_content", testContent)

    @Test
    fun gallery_galleryAccessibility_contentLargestFont() = largeFont("gallery_content", testContent)

    @Test
    fun gallery_contentLoading_storageError() = light("gallery_error", GalleryUiState.Error)

    @Test
    fun gallery_contentLoading_storageErrorDark() = dark("gallery_error", GalleryUiState.Error)

    @Test
    fun gallery_galleryAccessibility_errorLargestFont() = largeFont("gallery_error", GalleryUiState.Error)

    @Test
    fun gallery_contentLoading_refreshFailed() = light("gallery_refresh_failed", testContent.copy(refreshFailure = 1))

    @Test
    fun gallery_contentLoading_refreshFailedDark() =
        dark("gallery_refresh_failed", testContent.copy(refreshFailure = 1))

    @Test
    fun gallery_galleryAccessibility_refreshFailedLargestFont() =
        largeFont("gallery_refresh_failed", testContent.copy(refreshFailure = 1))

    private companion object {
        const val SETTLE_MILLIS = 500L
    }

    @Test
    fun gallery_emptyTabState_noScans() =
        snapshot(
            "gallery_scans_empty",
            GalleryUiState.Empty(),
            tab = GalleryTab.Scans,
        )

    @Test
    fun gallery_emptyTabState_noScansDark() =
        snapshot("gallery_scans_empty_dark", GalleryUiState.Empty(), dark = true, tab = GalleryTab.Scans)

    @Test
    fun gallery_galleryAccessibility_noScansLargestFont() =
        snapshot("gallery_scans_empty_font", GalleryUiState.Empty(), fontScale = 2f, tab = GalleryTab.Scans)

    private fun comingSoon(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) { Surface { ComingSoonScreen(onBack = {}) } }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun gallery_openASavedDesign_comingSoon() = comingSoon("coming_soon")

    @Test
    fun gallery_openASavedDesign_comingSoonDark() = comingSoon("coming_soon_dark", dark = true)

    @Test
    fun gallery_galleryAccessibility_comingSoonLargestFont() = comingSoon("coming_soon_font", fontScale = 2f)

    @Test
    fun deviceSupport_onDeviceArSupportDetection_checking() =
        snapshot("gallery_checking_ar", testContent, checkingAr = true)

    @Test
    fun deviceSupport_onDeviceArSupportDetection_checkingDark() =
        snapshot("gallery_checking_ar_dark", testContent, dark = true, checkingAr = true)

    @Test
    fun gallery_galleryAccessibility_checkingArLargestFont() =
        snapshot("gallery_checking_ar_font", testContent, fontScale = 2f, checkingAr = true)

    @Test
    fun gallery_galleryMainScreen_collapsed() {
        val items = List(8) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
        val long = GalleryUiState.Content(persistentListOf(GallerySectionUi(DateGroup.Older, items)), items.size)
        composeRule.setContent {
            RoomPlannerTheme { Surface { GalleryScreen(long, onAction = {}, formats = testFormats) } }
        }
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/gallery_collapsed.png")
    }

    @Test
    fun gallery_listAndGridViews_grid() = snapshot("gallery_grid", gridContent, grid = true)

    @Test
    fun gallery_listAndGridViews_gridDark() = snapshot("gallery_grid_dark", gridContent, dark = true, grid = true)

    @Test
    fun gallery_galleryAccessibility_gridLargestFont() =
        snapshot("gallery_grid_font", gridContent, fontScale = 2f, grid = true)

    @Test
    fun gallery_contentLoading_gridLoading() = snapshot("gallery_grid_loading", GalleryUiState.Loading, grid = true)

    private val noResults = testContent.copy(sections = persistentListOf(), matched = 0)

    @Test
    fun gallery_searchByName_noResultsScreen() = snapshot("gallery_no_results", noResults, query = "garage")

    @Test
    fun gallery_searchByName_noResultsDark() =
        snapshot(
            "gallery_no_results_dark",
            noResults,
            dark = true,
            query = "garage",
        )

    @Test
    fun gallery_galleryAccessibility_noResultsLargestFont() =
        snapshot("gallery_no_results_font", noResults, fontScale = 2f, query = "garage")

    private val chosen = persistentSetOf("1")

    @Test
    fun gallery_selectionMode_list() = snapshot("gallery_selection", testContent, selected = chosen)

    @Test
    fun gallery_selectionMode_listDark() =
        snapshot(
            "gallery_selection_dark",
            testContent,
            dark = true,
            selected = chosen,
        )

    @Test
    fun gallery_galleryAccessibility_selectionLargestFont() =
        snapshot("gallery_selection_font", testContent, fontScale = 2f, selected = chosen)

    @Test
    fun gallery_selectionMode_grid() = snapshot("gallery_selection_grid", gridContent, grid = true, selected = chosen)

    @Test
    fun gallery_selectionMode_gridDark() =
        snapshot("gallery_selection_grid_dark", gridContent, dark = true, grid = true, selected = chosen)

    @Test
    fun gallery_galleryAccessibility_selectionGridLargestFont() =
        snapshot("gallery_selection_grid_font", gridContent, fontScale = 2f, grid = true, selected = persistentSetOf())

    @Test
    fun gallery_galleryAccessibility_collapsedWithCancelLargestFont() {
        val items = List(8) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
        val long = GalleryUiState.Content(persistentListOf(GallerySectionUi(DateGroup.Older, items)), items.size)
        RuntimeEnvironment.setFontScale(2f)
        composeRule.setContent {
            RoomPlannerTheme { Surface { GalleryScreen(long, onAction = {}, formats = testFormats, query = "room") } }
        }
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/gallery_collapsed_cancel_font.png")
    }

    @Test
    fun gallery_createActionsOnTheMainScreen_starting() = snapshot("gallery_starting", testContent, launching = true)

    @Test
    fun gallery_createActionsOnTheMainScreen_startingDark() =
        snapshot("gallery_starting_dark", testContent, dark = true, launching = true)

    @Test
    fun gallery_galleryAccessibility_startingLargestFont() =
        snapshot("gallery_starting_font", testContent, fontScale = 2f, launching = true)

    /**
     * For the snapshots of the open menu only: one pixel may differ. With the popup open, the screen capture on macOS
     * leaves a single fully transparent pixel in the middle of the "+" button, and Linux (CI) paints it. It is not
     * there when the same screen is captured with the menu closed. Antialiasing differences between the two platforms
     * stay within the default colour distance.
     */
    private val oneTransparentPixel =
        RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(resultValidator = { it.pixelDifferences <= 1 }),
        )

    /** The menu is a window of its own, so the whole screen is captured. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun snapshotAddMenu(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                Surface { GalleryScreen(testContent, onAction = {}, formats = testFormats) }
            }
        }
        composeRule.onNodeWithContentDescription("Add new design or scan").performClick()
        composeRule.onNodeWithText("Add new scan").assertExists()
        captureScreenRoboImage("src/test/snapshots/$name.png", roborazziOptions = oneTransparentPixel)
    }

    @Test
    fun gallery_createActionsOnTheMainScreen_addMenu() = snapshotAddMenu("gallery_add_menu")

    @Test
    fun gallery_createActionsOnTheMainScreen_addMenuDark() = snapshotAddMenu("gallery_add_menu_dark", dark = true)

    @Test
    fun gallery_galleryAccessibility_addMenuLargestFont() = snapshotAddMenu("gallery_add_menu_font", fontScale = 2f)

    /** A dialog is a window of its own over the gallery. The clock is stopped: the spinner never comes to rest. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun snapshotDeletion(
        name: String,
        deletion: DeletionState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                Surface { GalleryScreen(testContent, onAction = {}, formats = testFormats, deletion = deletion) }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        captureScreenRoboImage("src/test/snapshots/$name.png")
    }

    private val deleteAll =
        DeletionState(DeleteConfirmation(persistentSetOf("1", "2"), DeleteScope.All, GalleryTab.Designs))

    @Test
    fun gallery_deleteConfirmation_deleteAll() = snapshotDeletion("gallery_delete_all", deleteAll)

    @Test
    fun gallery_deleteConfirmation_deleteAllDark() =
        snapshotDeletion("gallery_delete_all_dark", deleteAll, dark = true)

    @Test
    fun gallery_galleryAccessibility_deleteAllLargestFont() =
        snapshotDeletion("gallery_delete_all_font", deleteAll, fontScale = 2f)

    @Test
    fun gallery_galleryUpdatesAfterDeletion_spinner() =
        snapshotDeletion("gallery_deleting", DeletionState(blocking = true))

    @Test
    fun gallery_galleryUpdatesAfterDeletion_spinnerDark() =
        snapshotDeletion("gallery_deleting_dark", DeletionState(blocking = true), dark = true)

    @Test
    fun gallery_galleryAccessibility_spinnerLargestFont() =
        snapshotDeletion("gallery_deleting_font", DeletionState(blocking = true), fontScale = 2f)
}
