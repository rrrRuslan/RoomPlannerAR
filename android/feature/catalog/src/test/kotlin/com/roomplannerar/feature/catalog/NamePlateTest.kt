package com.roomplannerar.feature.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The names on the tiles and in the filter sheet of a 360dp phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text widths
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class NamePlateTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val names = catalogNames("models.json", "models")
    private val categories = catalogNames("menu.json", "categories")

    /** The names of the real catalog. */
    private fun catalogNames(
        file: String,
        list: String,
    ): List<String> =
        Json
            .parseToJsonElement(File("../../../infra/catalog/source/$file").readText())
            .jsonObject
            .getValue(list)
            .jsonArray
            .map {
                it.jsonObject
                    .getValue("name")
                    .jsonPrimitive.content
            }

    /** The width of a tile: the screen less the margins of 16 and the gaps of the grid (catalog.md, 2.2 and 3). */
    private fun tile(
        columns: Int,
        gap: Dp,
    ): Dp = (SCREEN - Spacing.lg * 2 - gap * (columns - 1)) / columns

    private fun plateWidth(
        fontScale: Float,
        gap: Dp,
    ): Dp {
        val columns = gridColumns(fontScale, SCREEN)
        // One column is a row: the picture of 96 and a space of 12 come before the plate.
        return if (columns == 1) tile(1, gap) - RowPictureWidth - Spacing.md else tile(columns, gap)
    }

    private fun show(
        fontScale: Float,
        width: Dp,
        shown: List<String>,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    shown.forEach { name ->
                        Box(Modifier.width(width)) {
                            NamePlate(name, Modifier.padding(Spacing.xs).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    private fun layouts(): List<TextLayoutResult> =
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node ->
                val found = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!(found)
                found.single()
            }

    /** A line that ends between two letters or digits of one word. */
    private fun TextLayoutResult.breaksAWord(): Boolean {
        val text = layoutInput.text.text
        return (0 until lineCount - 1).any { line ->
            val end = getLineEnd(line)
            !text[end - 1].isWhitespace() && text[end - 1] != '-' && !text[end].isWhitespace()
        }
    }

    private fun broken(
        fontScale: Float,
        gap: Dp,
        shown: List<String> = names,
    ): List<String> {
        show(fontScale, plateWidth(fontScale, gap), shown)
        val layouts = layouts()
        assertEquals(shown.size, layouts.size)
        return layouts.filter { it.breaksAWord() }.map { it.layoutInput.text.text }
    }

    private fun none(
        fontScale: Float,
        gap: Dp,
    ) {
        assertEquals(74, names.size)
        assertEquals(emptyList<String>(), broken(fontScale, gap))
    }

    @Test
    fun modelCatalog_categoryModelList_modelNamesKeepTheirWords() = none(1f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale115() = none(1.15f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale12() = none(1.2f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale13() = none(1.3f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale15() = none(1.5f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale16() = none(1.6f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale18() = none(1.8f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_modelNamesAtScale20() = none(2f, Spacing.sm)

    @Test
    fun modelCatalog_catalogScreensAreAccessible_twoColumnsStartAtScale12() {
        assertEquals(3, gridColumns(1.19f, SCREEN))
        assertEquals(2, gridColumns(1.2f, SCREEN))
    }

    @Test
    fun modelCatalog_roomSelection_categoryNamesKeepTheirWords() =
        assertEquals(emptyList<String>(), broken(1f, Spacing.lg, categories))

    @Test
    fun modelCatalog_catalogScreensAreAccessible_categoryNamesAtTheLargestScales() {
        assertEquals(emptyList<String>(), broken(2f, Spacing.lg, categories))
    }

    @Test
    fun modelCatalog_categoryModelList_aWordTooLongEvenForTheSmallestTextStillBreaks() {
        val word = "Entertainmentcentres"
        assertEquals(listOf(word), broken(1f, Spacing.sm, listOf(word)))
    }

    @Test
    fun modelCatalog_catalogScreensAreAccessible_theValueGoesBelowTheNameWhenTheyDoNotFit() {
        composeRule.setContent {
            RoomPlannerTheme {
                Column {
                    listOf("Room" to 200.dp, "Material" to 90.dp).forEach { (name, width) ->
                        NameAndValue(
                            name = { Text(name, Modifier.testTag(name)) },
                            value = { Text("12 selected", Modifier.testTag("$name value")) },
                            modifier = Modifier.width(width),
                        )
                    }
                }
            }
        }
        val room = composeRule.onNodeWithTag("Room").getUnclippedBoundsInRoot()
        val roomValue = composeRule.onNodeWithTag("Room value").getUnclippedBoundsInRoot()
        assertTrue(roomValue.left >= room.right)
        assertTrue(roomValue.top < room.bottom)
        val material = composeRule.onNodeWithTag("Material").getUnclippedBoundsInRoot()
        val materialValue = composeRule.onNodeWithTag("Material value").getUnclippedBoundsInRoot()
        assertTrue(materialValue.top >= material.bottom)
        assertEquals(emptyList<String>(), layouts().filter { it.breaksAWord() }.map { it.layoutInput.text.text })
    }

    @Test
    fun modelCatalog_catalogScreensAreAccessible_theSheetTitleAndClearAllKeepTheirWords() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.setContent { RoomPlannerTheme { FilterSheetContent(sampleSheet, onAction = {}) } }
        val shown = layouts()
        assertTrue(shown.map { it.layoutInput.text.text }.containsAll(listOf("Filter", "Clear All")))
        assertEquals(emptyList<String>(), shown.filter { it.breaksAWord() }.map { it.layoutInput.text.text })
    }

    private companion object {
        val SCREEN = 360.dp
    }
}
