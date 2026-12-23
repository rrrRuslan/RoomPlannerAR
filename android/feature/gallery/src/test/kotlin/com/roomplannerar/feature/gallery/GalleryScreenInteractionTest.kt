package com.roomplannerar.feature.gallery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
class GalleryScreenInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<GalleryAction>()
    private var state by mutableStateOf<GalleryUiState>(testContent)

    private fun show(initial: GalleryUiState) {
        state = initial
        composeRule.setContent {
            RoomPlannerTheme { GalleryScreen(state, onAction = actions::add, formats = testFormats) }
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
        composeRule.onNodeWithContentDescription(name, substring = true).assertExists()
    }

    @Test
    fun gallery_emptyTabState_noDesigns() {
        show(GalleryUiState.Empty)

        composeRule.onNodeWithText("No designs yet").assertExists()
        composeRule.onNodeWithText("0 items").assertExists()
    }

    @Test
    fun gallery_contentLoading_refreshFailsAfterContentWasShown() {
        show(testContent.copy(refreshFailed = true))

        composeRule.onNodeWithContentDescription("Kitchen, ", substring = true).assertExists()
        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<GalleryAction>(GalleryAction.Retry), actions)
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun localization_LocaleAwareNumberFormatting_galleryCounterFollowsTheRegion() {
        state = testContent.copy(itemCount = 1_000)
        composeRule.setContent { RoomPlannerTheme { GalleryScreen(state, onAction = {}) } }

        composeRule.onNodeWithText("1.000 items").assertExists()
    }
}
