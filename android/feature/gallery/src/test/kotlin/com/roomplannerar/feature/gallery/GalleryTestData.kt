package com.roomplannerar.feature.gallery

import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.ui.format.DeviceFormats
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneOffset

internal val testFormats = DeviceFormats(region = "US", is24Hour = false, zone = ZoneOffset.UTC)

internal val testSavedAt: Instant = Instant.parse("2026-12-12T15:05:00Z")

private const val LONG_NAME = "Living room with the long corner sofa, two bookcases and a reading nook by the window"

/** Two groups; a long name and a short one, both without a preview. */
internal val testContent =
    GalleryUiState.Content(
        sections =
            persistentListOf(
                GallerySectionUi(DateGroup.Previous7Days, persistentListOf(GalleryItemUi("1", "Kitchen", testSavedAt))),
                GallerySectionUi(DateGroup.Older, persistentListOf(GalleryItemUi("2", LONG_NAME, testSavedAt))),
            ),
        itemCount = 2,
    )

/** One group of four items: a full row of the grid and a started one. */
internal val gridContent =
    GalleryUiState.Content(
        sections =
            persistentListOf(
                GallerySectionUi(
                    DateGroup.Previous7Days,
                    persistentListOf(
                        GalleryItemUi("1", "Kitchen", testSavedAt),
                        GalleryItemUi("2", LONG_NAME, testSavedAt),
                        GalleryItemUi("3", "Hall", testSavedAt),
                        GalleryItemUi("4", "Bedroom", testSavedAt),
                    ),
                ),
            ),
        itemCount = 4,
    )
