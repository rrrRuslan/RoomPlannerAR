package com.roomplannerar.nativeapp.navigation

import kotlinx.serialization.Serializable

/** Type-safe destination (Navigation Compose). Other features add their own destinations next to this one. */
@Serializable
data object GalleryDestination

/** Stands for screens of later slices. */
@Serializable
data object ComingSoonDestination
