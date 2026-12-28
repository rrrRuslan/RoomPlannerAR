package com.roomplannerar.feature.catalog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.roomplannerar.core.data.images.ImageState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.TitleTopBar
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val SETTLE_MILLIS = 500L
private const val NARROW = "w360dp-h800dp-xhdpi"
private const val LONG_TITLE = "Entertainmentcentres"

/**
 * The key looks of the catalog in Light, Dark and with the largest font.
 * Baselines: `./gradlew recordRoborazziDebug`, check: `verifyRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
@OptIn(ExperimentalRoborazziApi::class)
class CatalogScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** Drawn stand-ins for posters and previews; the previews have a transparent background like the real ones. */
    private inner class DrawnPictures : PictureSource {
        override fun observe(url: String): Flow<ImageState> = flowOf(ImageState.Ready(picture(url)))

        override fun discard(url: String) = Unit

        private fun picture(url: String): File {
            val icon = url.startsWith("icon")
            val size = if (icon) 72 else 500
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint()
            paint.color =
                when {
                    icon -> Color.WHITE
                    url.startsWith("poster") -> Color.rgb(120, 150, 170)
                    url.endsWith("1") -> Color.WHITE
                    url.endsWith("2") -> Color.BLACK
                    else -> Color.rgb(190, 120, 80)
                }
            val inset = size / 8f
            canvas.drawRoundRect(inset, inset * 2, size - inset, size - inset, inset, inset, paint)
            return File(folder.root, "${url.hashCode()}.png").also { file ->
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        options: RoborazziOptions = RoborazziOptions(),
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        val loader = PictureLoader(DrawnPictures(), Dispatchers.Unconfined)
        composeRule.mainClock.autoAdvance = false // freeze the pulse and the turning ring
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalPictureLoader provides loader) { Surface { content() } }
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png", roborazziOptions = options)
    }

    /**
     * For `catalog_font` only: one pixel may differ. macOS and Linux (CI) round the half transparent picture of a
     * "coming soon" card differently. That is one level of 255, within the default colour distance, except for one
     * pixel on its rounded corner (242, 1542), where it is two.
     */
    private val onePixelOfTheCorner =
        RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(resultValidator = { it.pixelDifferences <= 1 }),
        )

    private fun catalog(
        name: String,
        state: CatalogUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { CatalogScreen(state, onAction = {}) }

    private fun category(
        name: String,
        state: CategoryUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { CategoryScreen(state, cards = { sampleCards }, onAction = {}) }

    @Test
    fun modelCatalog_roomSelection_catalogScreen() = catalog("catalog", sampleCatalog)

    @Test
    fun modelCatalog_roomSelection_catalogScreenDark() = catalog("catalog_dark", sampleCatalog, dark = true)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_catalogLargestFont() =
        snapshot("catalog_font", fontScale = 2f, options = onePixelOfTheCorner) {
            CatalogScreen(sampleCatalog, onAction = {})
        }

    @Test
    fun modelCatalog_catalogScreensAreAccessible_catalogTwoColumns() =
        catalog(
            "catalog_font15",
            sampleCatalog,
            fontScale = 1.5f,
        )

    @Test
    fun modelCatalog_roomSelection_roomWithoutCategories() =
        catalog(
            "catalog_no_categories",
            sampleCatalog.copy(categories = persistentListOf()),
        )

    @Test
    fun modelCatalog_catalogAvailabilityStates_loading() = catalog("catalog_loading", CatalogUiState.Loading)

    @Test
    fun modelCatalog_catalogAvailabilityStates_offline() =
        catalog(
            "catalog_offline",
            CatalogUiState.Offline(stillOffline = true),
        )

    @Test
    fun modelCatalog_catalogAvailabilityStates_errorDark() =
        catalog(
            "catalog_error_dark",
            CatalogUiState.Error,
            dark = true,
        )

    @Test
    fun modelCatalog_catalogAvailabilityStates_validEmptyCatalog() = catalog("catalog_empty", CatalogUiState.Empty)

    @Test
    fun modelCatalog_categoryModelList_cardStates() = category("category_cards", sampleCategory)

    @Test
    fun modelCatalog_categoryModelList_cardStatesDark() = category("category_cards_dark", sampleCategory, dark = true)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_cardsLargestFont() =
        category(
            "category_cards_font",
            sampleCategory,
            fontScale = 2f,
        )

    /** A 360dp phone, where "Contemporary" does not fit a tile with the usual text. */
    private fun narrowNames(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        val named =
            sampleCategory.copy(
                models =
                    sampleCategory.models
                        .mapIndexed { index, model ->
                            if (index == 1) model.copy(name = "Contemporary Sleek") else model
                        }.toImmutableList(),
            )
        category(name, named, dark, fontScale)
    }

    @Test
    @Config(qualifiers = NARROW)
    fun modelCatalog_categoryModelList_wordsKeptWhole() = narrowNames("category_names_360")

    @Test
    @Config(qualifiers = NARROW)
    fun modelCatalog_categoryModelList_wordsKeptWholeDark() = narrowNames("category_names_360_dark", dark = true)

    @Test
    @Config(qualifiers = NARROW)
    fun modelCatalog_catalogScreensAreAccessible_wordsKeptWholeLargestFont() =
        narrowNames("category_names_360_font", fontScale = 2f)

    @Test
    @Config(qualifiers = NARROW)
    fun modelCatalog_catalogScreensAreAccessible_wordsKeptWholeLargestFontDark() =
        narrowNames("category_names_360_font_dark", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = NARROW)
    fun modelCatalog_catalogScreensAreAccessible_filterValuesBelowLongNames() =
        sheet(
            "filter_main_360_font",
            sampleSheet.copy(
                types =
                    sampleSheet.types
                        .map { if (it.id == "material") it.copy(name = "Upholstery material", selected = 3) else it }
                        .toImmutableList(),
            ),
            fontScale = 2f,
        )

    private fun sheet(
        name: String,
        state: FilterSheetUi,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { FilterSheetContent(state, onAction = {}) }

    @Test
    fun modelCatalog_tagFiltering_mainPage() = sheet("filter_main", sampleSheet)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_mainPageLargestFont() =
        sheet(
            "filter_main_font",
            sampleSheet,
            fontScale = 2f,
        )

    @Test
    fun modelCatalog_tagFiltering_typePage() = sheet("filter_type", sampleRoomPage)

    @Test
    fun modelCatalog_tagFiltering_typePageDark() = sheet("filter_type_dark", sampleRoomPage, dark = true)

    @Test
    fun modelCatalog_tagFiltering_sheetOverTheGrid() {
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            RoomPlannerTheme {
                CategoryScreen(sampleCategory.copy(sheet = sampleSheet), cards = { sampleCards }, onAction = {})
            }
        }
        composeRule.waitForIdle()
        captureScreenRoboImage("src/test/snapshots/filter_sheet.png")
    }

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_chips() =
        category(
            "category_chips",
            sampleCategory.copy(chips = sampleChips, canFilter = true),
        )

    @Test
    fun modelCatalog_catalogScreensAreAccessible_chipsLargestFont() =
        category("category_chips_font", sampleCategory.copy(chips = sampleChips, canFilter = true), fontScale = 2f)

    @Test
    fun modelCatalog_tagFiltering_noModelMatchesTheFilter() =
        category(
            "category_filtered_empty",
            sampleCategory.copy(models = persistentListOf(), chips = sampleChips, canFilter = true),
        )

    @Test
    fun modelCatalog_catalogAvailabilityStates_replacementOffline() =
        category(
            "category_offline",
            CategoryUiState.Offline(),
        )

    @Test
    fun modelCatalog_modelReplacementSelection_noReplacements() =
        category(
            "category_unavailable",
            CategoryUiState.Unavailable("Chairs"),
        )

    @Test
    fun modelCatalog_tagFiltering_noModelMatchesTheFilterDark() =
        category(
            "category_filtered_empty_dark",
            sampleCategory.copy(models = persistentListOf(), chips = sampleChips, canFilter = true),
            dark = true,
        )

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_chipsDark() =
        category("category_chips_dark", sampleCategory.copy(chips = sampleChips, canFilter = true), dark = true)

    @Test
    fun modelCatalog_modelReplacementSelection_noReplacementsDark() =
        category("category_unavailable_dark", CategoryUiState.Unavailable("Chairs"), dark = true)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_typePageLargestFont() =
        sheet("filter_type_font", sampleRoomPage, fontScale = 2f)

    @Test
    fun modelCatalog_roomSelection_roomWithoutIconAndWithALongName() =
        catalog(
            "catalog_room_names",
            sampleCatalog.copy(
                rooms =
                    persistentListOf(
                        RoomUi("studio", "Studio apartment with a sleeping area", "poster-studio", null, true),
                        sampleRooms[1],
                        sampleRooms[2],
                    ),
                selectedRoomId = "studio",
            ),
        )

    @Test
    fun modelCatalog_catalogScreensAreAccessible_longWordOfTheTitleGetsARowOfItsOwn() {
        composeRule.setContent {
            RoomPlannerTheme {
                Box(Modifier.width(200.dp)) {
                    TitleTopBar(
                        title = LONG_TITLE,
                        backLabel = stringResource(R.string.catalog_back),
                        onBack = {},
                    )
                }
            }
        }

        val back = composeRule.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText(LONG_TITLE).getUnclippedBoundsInRoot()
        assertTrue(title.top >= back.bottom)
    }
}
