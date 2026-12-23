package com.roomplannerar.nativeapp.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roomplannerar.feature.gallery.ComingSoonScreen
import com.roomplannerar.feature.gallery.GalleryRoute

@Composable
fun RoomPlannerNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = GalleryDestination,
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
    ) {
        composable<GalleryDestination> {
            GalleryRoute(onOpenComingSoon = { navController.navigate(ComingSoonDestination) })
        }
        composable<ComingSoonDestination> {
            // Back to the gallery by name: a second tap must not remove the gallery as well.
            ComingSoonScreen(onBack = { navController.popBackStack(GalleryDestination, inclusive = false) })
        }
    }
}
