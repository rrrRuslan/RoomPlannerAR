package com.roomplannerar.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.connectivity.ConnectionBanner
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import com.roomplannerar.nativeapp.navigation.RoomPlannerNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val bannerViewModel: ConnectionBannerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoomPlannerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val banner by bannerViewModel.banner.collectAsStateWithLifecycle()
                    val insets = remember { TopBannerInsetState() }
                    Box(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalTopBannerInset provides insets) { RoomPlannerNavHost() }
                        // Above the navigator, so the banner survives navigation and covers every screen.
                        ConnectionBannerHost(kind = banner.toKind(), insets = insets)
                    }
                }
            }
        }
    }
}

private fun ConnectionBanner.toKind(): BannerKind? =
    when (this) {
        ConnectionBanner.None -> null
        ConnectionBanner.Lost -> BannerKind.Lost
        ConnectionBanner.Restored -> BannerKind.Restored
    }
