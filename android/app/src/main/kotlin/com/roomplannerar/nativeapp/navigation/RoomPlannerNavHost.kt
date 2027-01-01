package com.roomplannerar.nativeapp.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roomplannerar.core.data.catalog.ModelInsertionTarget
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.feature.arentry.ArEntryRoute
import com.roomplannerar.feature.arentry.ArEntryViewModel
import com.roomplannerar.feature.arsession.ArSessionRoute
import com.roomplannerar.feature.arsession.ArSessionViewModel
import com.roomplannerar.feature.catalog.CatalogRoute
import com.roomplannerar.feature.consent.PrivacyRoute
import com.roomplannerar.feature.gallery.ComingSoonScreen
import com.roomplannerar.feature.gallery.GalleryRoute
import com.roomplannerar.feature.guide.GuideRoute

/** The main screen under the steps before AR. */
typealias GalleryContent =
    @Composable (
        onOpenComingSoon: () -> Unit,
        onCreate: (GalleryItemKind) -> Unit,
        checking: Boolean,
        opening: Boolean,
        onOpenGuide: () -> Unit,
    ) -> Unit

/**
 * The screens of the app. All but the AR screen and the guide (its full-screen video) lie inside the system bars and
 * the display cutout; the guide keeps clear of them itself. The keyboard is
 * not part of this padding: a screen with a text field handles `WindowInsets.ime` itself.
 *
 * The parameters are for tests, which have no Hilt graph.
 */
@Composable
fun RoomPlannerNavHost(
    modifier: Modifier = Modifier,
    arEntry: @Composable () -> ArEntryViewModel = { hiltViewModel() },
    arSession: @Composable () -> ArSessionViewModel = { hiltViewModel() },
    catalog: @Composable (target: ModelInsertionTarget, onClose: () -> Unit) -> Unit = { target, onClose ->
        CatalogRoute(target = target, onClose = onClose)
    },
    guide: @Composable (onClose: () -> Unit) -> Unit = { onClose ->
        GuideRoute(onClose = onClose, privacy = { back, placed -> PrivacyRoute(onBack = back, modifier = placed) })
    },
    gallery: GalleryContent = { openComingSoon, create, checking, opening, openGuide ->
        GalleryRoute(
            onOpenComingSoon = openComingSoon,
            onCreate = create,
            onOpenGuide = openGuide,
            creating = checking,
            opening = opening,
        )
    },
) {
    val navController = rememberNavController()
    // Back to the gallery by name: a second tap must not remove the gallery as well.
    val toGallery: () -> Unit = { navController.popBackStack(GalleryDestination, inclusive = false) }
    NavHost(
        navController = navController,
        startDestination = GalleryDestination,
        modifier = modifier.fillMaxSize(),
    ) {
        composable<GalleryDestination> {
            val openStub = { navController.navigate(ComingSoonDestination) }
            InsideSystemBars {
                ArEntryRoute(
                    onOpenAr = { kind ->
                        // Room scanning comes with its own screen.
                        if (kind == GalleryItemKind.Design) navController.navigate(ArSessionDestination) else openStub()
                    },
                    viewModel = arEntry(),
                ) { checking, opening, start ->
                    gallery(openStub, start, checking, opening) { navController.navigate(GuideDestination) }
                }
            }
        }
        composable<ArSessionDestination> {
            ArSessionRoute(onExit = toGallery, viewModel = arSession(), catalog = catalog)
        }
        composable<GuideDestination> {
            guide(toGallery)
        }
        composable<ComingSoonDestination> {
            InsideSystemBars { ComingSoonScreen(onBack = toGallery) }
        }
    }
}

@Composable
private fun InsideSystemBars(content: @Composable () -> Unit) {
    // Not the keyboard: a screen with a text field decides itself what moves above it.
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) { content() }
}
