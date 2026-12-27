package com.roomplannerar.feature.gallery

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult

/** Shows a message with an action until it is used or swiped away; returns what the gallery has to do. */
internal suspend fun SnackbarHostState.showRetry(
    message: String,
    retry: String,
): GalleryAction =
    when (showSnackbar(message, retry, duration = SnackbarDuration.Indefinite)) {
        SnackbarResult.ActionPerformed -> GalleryAction.Retry
        SnackbarResult.Dismissed -> GalleryAction.RefreshErrorDismissed
    }
