package com.roomplannerar.feature.catalog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.data.catalog.ImageState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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

/**
 * The key looks of the catalog in Light, Dark and with the largest font.
 * Baselines: `./gradlew recordRoborazziDebug`, check: `verifyRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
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
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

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
    fun catalog() = catalog("catalog", sampleCatalog)

    @Test
    fun catalog_dark() = catalog("catalog_dark", sampleCatalog, dark = true)

    @Test
    fun catalog_font() = catalog("catalog_font", sampleCatalog, fontScale = 2f)

    @Test
    fun catalog_font15() = catalog("catalog_font15", sampleCatalog, fontScale = 1.5f)

    @Test
    fun catalog_noCategories() = catalog("catalog_no_categories", sampleCatalog.copy(categories = persistentListOf()))

    @Test
    fun catalog_loading() = catalog("catalog_loading", CatalogUiState.Loading)

    @Test
    fun catalog_offline() = catalog("catalog_offline", CatalogUiState.Offline(stillOffline = true))

    @Test
    fun catalog_error_dark() = catalog("catalog_error_dark", CatalogUiState.Error, dark = true)

    @Test
    fun catalog_empty() = catalog("catalog_empty", CatalogUiState.Empty)

    @Test
    fun category_cards() = category("category_cards", sampleCategory)

    @Test
    fun category_cards_dark() = category("category_cards_dark", sampleCategory, dark = true)

    @Test
    fun category_cards_font() = category("category_cards_font", sampleCategory, fontScale = 2f)
}
