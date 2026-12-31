package com.roomplannerar.core.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable

/** The system "Back" sends the app to the background, like the home button: nothing is answered or skipped. */
@Composable
fun MinimiseOnBack() {
    val activity = LocalActivity.current
    BackHandler { activity?.moveTaskToBack(true) }
}
