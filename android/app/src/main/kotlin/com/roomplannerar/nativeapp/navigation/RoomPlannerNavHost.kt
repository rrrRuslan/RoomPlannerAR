package com.roomplannerar.nativeapp.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roomplannerar.feature.arentry.ArEntryRoute
import com.roomplannerar.feature.gallery.ComingSoonScreen
import com.roomplannerar.feature.gallery.GalleryRoute

/**
 * The screens of the app, inside the system bars and the display cutout. The keyboard is not part of this padding: a
 * screen with a text field handles `WindowInsets.ime` itself.
 */
@Composable
fun RoomPlannerNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = GalleryDestination,
        // Not the keyboard: a screen with a text field decides itself what moves above it.
        modifier =
            modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout),
            ),
    ) {
        composable<GalleryDestination> {
            val openStub = { navController.navigate(ComingSoonDestination) }
            // TODO(KAN-87, second PR): the AR screen instead of the stub.
            ArEntryRoute(onOpenAr = { openStub() }) { checking, opening, start ->
                GalleryRoute(onOpenComingSoon = openStub, onCreate = start, creating = checking, opening = opening)
            }
        }
        composable<ComingSoonDestination> {
            // Back to the gallery by name: a second tap must not remove the gallery as well.
            ComingSoonScreen(onBack = { navController.popBackStack(GalleryDestination, inclusive = false) })
        }
    }
}
