package com.roomplannerar.nativeapp.navigation

import kotlinx.serialization.Serializable

/** Type-safe destination (Navigation Compose). Other features add their own destinations next to this one. */
@Serializable
data object GalleryDestination

/** The AR screen of a new design; it opens only after the steps of `ar-entry`. */
@Serializable
data object ArSessionDestination

/** The user guide, over the gallery, which keeps its state under it. */
@Serializable
data object GuideDestination

/** Stands for screens of later slices. */
@Serializable
data object ComingSoonDestination
