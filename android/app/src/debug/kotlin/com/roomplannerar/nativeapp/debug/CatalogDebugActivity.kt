package com.roomplannerar.nativeapp.debug

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import com.roomplannerar.feature.catalog.CatalogRoute
import com.roomplannerar.feature.catalog.ReplacementRequest
import com.roomplannerar.nativeapp.ConnectionBannerViewModel
import com.roomplannerar.nativeapp.R
import com.roomplannerar.nativeapp.toKind
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.serialization.Serializable
import com.roomplannerar.core.data.catalog.Surface as PlacementSurface

@Serializable
private data object DebugMenu

/** Without a category the catalog adds a model; with one it replaces. */
@Serializable
private data class DebugCatalog(
    val categoryId: String? = null,
    val surface: String = "Floor",
    val holdsItems: Boolean = false,
    val standsOnAnother: Boolean = false,
)

/**
 * The entry of the catalog in debug builds, with its own launcher icon. The launch data is loaded by the
 * application, so the catalog works without the launch screens.
 */
@AndroidEntryPoint
class CatalogDebugActivity : ComponentActivity() {
    private val bannerViewModel: ConnectionBannerViewModel by viewModels()
    private val viewModel: CatalogDebugViewModel by viewModels()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
        window.setBackgroundDrawableResource(R.color.window_background)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoomPlannerTheme {
                Surface(Modifier.fillMaxSize()) {
                    val banner by bannerViewModel.banner.collectAsStateWithLifecycle()
                    val insets = remember { TopBannerInsetState() }
                    Box(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalTopBannerInset provides insets) { Screens() }
                        ConnectionBannerHost(kind = banner.toKind(), insets = insets)
                    }
                }
            }
        }
    }

    @Composable
    private fun Screens() {
        val navController = rememberNavController()
        NavHost(
            navController = navController,
            startDestination = DebugMenu,
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
        ) {
            composable<DebugMenu> {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                CatalogDebugScreen(
                    uiState = state,
                    onAdd = { navController.navigate(DebugCatalog()) },
                    onReplace = {
                        navController.navigate(
                            DebugCatalog(it.categoryId, it.surface.name, it.holdsItems, it.standsOnAnother),
                        )
                    },
                )
            }
            composable<DebugCatalog> { entry ->
                val args = entry.toRoute<DebugCatalog>()
                CatalogRoute(
                    target = viewModel::deliver,
                    onClose = { navController.popBackStack(DebugMenu, inclusive = false) },
                    replacement =
                        args.categoryId?.let {
                            ReplacementRequest(
                                categoryId = it,
                                surface = PlacementSurface.valueOf(args.surface),
                                holdsItems = args.holdsItems,
                                standsOnAnother = args.standsOnAnother,
                            )
                        },
                )
            }
        }
    }
}
