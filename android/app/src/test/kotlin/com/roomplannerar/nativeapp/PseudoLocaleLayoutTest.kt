package com.roomplannerar.nativeapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.ErrorState
import com.roomplannerar.core.ui.OfflineState
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.feature.gallery.GalleryItemUi
import com.roomplannerar.feature.gallery.GalleryScreen
import com.roomplannerar.feature.gallery.GallerySectionUi
import com.roomplannerar.feature.gallery.GalleryUiState
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

/**
 * Longer-text check on the narrowest supported width (320dp) with the accented pseudo-locale (en-XA, about 30% longer).
 * The pseudo-locale exists only in debug builds.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rXA-w320dp-h640dp-xhdpi")
class PseudoLocaleLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(
        name: String,
        content: @Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun localization_LayoutsTolerateLongerTranslations_pseudoLocale_gallery() =
        snapshot("pseudo_gallery") {
            GalleryScreen(
                uiState =
                    GalleryUiState.Content(
                        sections =
                            persistentListOf(
                                GallerySectionUi(
                                    DateGroup.Previous7Days,
                                    persistentListOf(GalleryItemUi("1", "Living room", Instant.EPOCH)),
                                ),
                            ),
                        itemCount = 1,
                    ),
                onAction = {},
                // A fixed zone: the date must not depend on the machine that records the snapshot.
                formats = DeviceFormats(region = "US", is24Hour = false, zone = ZoneOffset.UTC),
            )
        }

    @Test
    fun localization_LayoutsTolerateLongerTranslations_pseudoLocale_galleryEmpty() =
        snapshot("pseudo_gallery_empty") { GalleryScreen(uiState = GalleryUiState.Empty(), onAction = {}) }

    @Test
    fun localization_LayoutsTolerateLongerTranslations_pseudoLocale_offline() =
        snapshot("pseudo_offline") {
            OfflineState(onRetry = {}, stillOffline = true)
        }

    @Test
    fun localization_LayoutsTolerateLongerTranslations_pseudoLocale_error() =
        snapshot("pseudo_error") {
            ErrorState(onRetry = {})
        }

    @Test
    fun localization_LayoutsTolerateLongerTranslations_pseudoLocale_banners() =
        snapshot("pseudo_banner_restored") {
            ConnectionBannerHost(
                kind = BannerKind.Restored,
                insets = TopBannerInsetState(),
                safeTop = 24.dp,
                reduceMotion = true,
            )
        }
}
