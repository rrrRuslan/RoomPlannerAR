package com.roomplannerar.nativeapp.debug

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.catalog.ReplacementRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h914dp")
class CatalogDebugTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun modelCatalog_catalogEntryAndExit_debugEntryShowsTheDeliveredModel() {
        var replaced: ReplacementRequest? = null
        val state =
            CatalogDebugUiState(listOf(DebugCategory("chairs", "Chairs")), Delivered("Oslo chair", 2, "GLB"))
        composeRule.setContent {
            RoomPlannerTheme { CatalogDebugScreen(state, onAdd = {}, onReplace = { replaced = it }) }
        }
        composeRule.onNodeWithText("Delivered: Oslo chair, version 2, format GLB").assertExists()
        composeRule.onNodeWithText("Other models stand on it").performClick()
        composeRule.onNodeWithText("Replace in Chairs").performClick()
        assertEquals(ReplacementRequest("chairs", Surface.Floor, holdsItems = true), replaced)
    }

    @Test
    fun modelCatalog_catalogEntryAndExit_debugEntryReadsTheFormatFromTheFile() {
        assertEquals("GLB", formatOf(folder.newFile().apply { writeText("glTF....") }))
        assertEquals("unknown", formatOf(folder.newFile().apply { writeText("PK") }))
    }
}
