package com.roomplannerar.feature.gallery

import androidx.compose.ui.test.junit4.v2.createComposeRule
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

    @Test
    fun skeleton_gallerySample_retryButtonSendsRetryAction() {
        val actions = mutableListOf<GalleryAction>()
        composeRule.setContent {
            RoomPlannerTheme { GalleryScreen(uiState = GalleryUiState.Error, onAction = actions::add) }
        }

        composeRule.onNodeWithText("Retry").performClick()

        assertEquals(listOf<GalleryAction>(GalleryAction.Retry), actions)
    }
}
