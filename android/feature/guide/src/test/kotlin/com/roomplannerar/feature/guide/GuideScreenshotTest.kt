package com.roomplannerar.feature.guide

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.data.images.ImageState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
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
private const val NARROWEST = "w320dp-h700dp-xhdpi"
private val LongTitles =
    listOf("Model Categories Menu Operations", "Creating the First Session", "Save, Manage & Export PDF")

/**
 * The menu of the guide in its states, Light and Dark, and with the largest font.
 * Baselines: `./gradlew recordRoborazziDebug`, check: `verifyRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
@OptIn(ExperimentalRoborazziApi::class)
class GuideScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** A drawn black icon, like the monochrome files of the backend; the other addresses have none. */
    private inner class DrawnIcons : IconSource {
        override fun observe(url: String): Flow<ImageState> {
            if (url != "icon") return flowOf(ImageState.Unavailable)
            val bitmap = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawCircle(36f, 36f, 30f, Paint().apply { color = Color.BLACK })
            val file = File(folder.root, "icon.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return flowOf(ImageState.Ready(file))
        }

        override fun discard(url: String) = Unit
    }

    private val topics =
        GuideUiState.Content(
            persistentListOf(
                SectionUi(
                    GuideSection.Designs,
                    persistentListOf(
                        TopicUi("first", "Placing your first model", "icon"),
                        TopicUi("save", "Saving and restoring a design", "missing"),
                    ),
                ),
                SectionUi(GuideSection.Scans, persistentListOf(TopicUi("corners", "Corner capture"))),
            ),
        )

    private val longTopics =
        GuideUiState.Content(
            persistentListOf(
                SectionUi(
                    GuideSection.Designs,
                    persistentListOf(
                        TopicUi("menu", LongTitles[0], "icon"),
                        TopicUi("session", LongTitles[1]),
                        TopicUi("pdf", LongTitles[2], "icon"),
                    ),
                ),
            ),
        )

    private fun show(
        dark: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        val icons = IconLoader(DrawnIcons(), Dispatchers.Unconfined)
        composeRule.mainClock.autoAdvance = false // freeze the pulse
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalIconLoader provides icons) { Surface { content() } }
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
    }

    private fun menu(
        name: String,
        state: GuideUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        show(dark, fontScale) { GuideScreen(state, onAction = {}) }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    /** A line that ends between two letters or digits of one word. */
    private fun brokenWords(): List<String> =
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .mapNotNull { node ->
                val found = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!(found)
                val layout = found.single()
                val text = layout.layoutInput.text.text
                text.takeIf {
                    (0 until layout.lineCount - 1).any { line ->
                        val end = layout.getLineEnd(line)
                        !text[end - 1].isWhitespace() && !text[end].isWhitespace()
                    }
                }
            }

    @Test
    fun userGuide_guideMenuSections_bothSectionsWithAndWithoutIcons() = menu("guide_menu", topics)

    @Test
    fun userGuide_guideMenuSections_bothSectionsDark() = menu("guide_menu_dark", topics, dark = true)

    @Test
    fun userGuide_guideMenuStates_loading() = menu("guide_loading", GuideUiState.Loading)

    @Test
    fun userGuide_guideMenuStates_offline() = menu("guide_offline", GuideUiState.Offline(stillOffline = true))

    @Test
    fun userGuide_guideMenuStates_errorDark() = menu("guide_error_dark", GuideUiState.Error, dark = true)

    @Test
    fun userGuide_guideMenuStates_empty() = menu("guide_empty", GuideUiState.Empty())

    @Test
    fun userGuide_guidePlayerNavigation_pageOfATopic() {
        show(dark = false, fontScale = 1f) { PlayerScreen(samplePlayer, onBack = {}) }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/guide_player_page.png")
    }

    @Test
    @Config(qualifiers = NARROW)
    fun userGuide_guideScreensAreAccessible_largestFontInTheMenu() {
        menu("guide_menu_360_font", longTopics, fontScale = 2f)
        assertEquals(emptyList<String>(), brokenWords())
    }

    @Test
    @Config(qualifiers = NARROW)
    fun userGuide_guideScreensAreAccessible_largestFontInTheMenuDark() =
        menu("guide_menu_360_font_dark", longTopics, dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = NARROWEST)
    fun userGuide_guideScreensAreAccessible_largestFontOnTheNarrowestPhone() {
        show(dark = false, fontScale = 2f) { GuideScreen(longTopics, onAction = {}) }
        assertEquals(emptyList<String>(), brokenWords())
    }
}
