package com.roomplannerar.nativeapp

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.connectivity.ConnectionBanner
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import com.roomplannerar.feature.consent.ConsentRoute
import com.roomplannerar.feature.launch.ForcedUpdateGate
import com.roomplannerar.feature.launch.LaunchRoute
import com.roomplannerar.feature.onboarding.OnboardingRoute
import com.roomplannerar.nativeapp.navigation.AppStages
import com.roomplannerar.nativeapp.navigation.RoomPlannerNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val bannerViewModel: ConnectionBannerViewModel by viewModels()

    private val appState: AppStateViewModel by viewModels()

    /** The system bar icons and the window background are set once per activity, and it is not recreated. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
        window.setBackgroundDrawableResource(R.color.window_background)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // System splash on Android 12+ (and its compat version before); the branded splash follows at once.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Not a restore: the app was closed, so interrupted onboarding starts over.
        if (savedInstanceState == null) appState.onNewActivity()
        enableEdgeToEdge()
        setContent {
            RoomPlannerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val banner by bannerViewModel.banner.collectAsStateWithLifecycle()
                    val insets = remember { TopBannerInsetState() }
                    Box(Modifier.fillMaxSize()) {
                        val stage by appState.stage.collectAsStateWithLifecycle()
                        // Mid-session forced update: over the navigator (which it hides from the screen reader and
                        // from focus while it is up), under the connection banner.
                        // The insets are provided around the gate: its own screen also moves below the banner.
                        CompositionLocalProvider(LocalTopBannerInset provides insets) {
                            ForcedUpdateGate(Modifier.fillMaxSize()) {
                                AppStages(
                                    stage = stage,
                                    // The launch screens never come back after the launch.
                                    launch = { LaunchRoute(onFinished = appState::onLaunchFinished) },
                                    consent = { ConsentRoute(onDone = appState::onConsentAnswered) },
                                    onboarding = {
                                        OnboardingRoute(video = {
                                            _,
                                            skip,
                                            _,
                                            ->
                                            LaunchedEffect(Unit) { skip() }
                                        })
                                    },
                                    home = { RoomPlannerNavHost() },
                                )
                            }
                        }
                        // Above the navigator, so the banner survives navigation and covers every screen.
                        ConnectionBannerHost(kind = banner.toKind(), insets = insets)
                    }
                }
            }
        }
    }
}

internal fun ConnectionBanner.toKind(): BannerKind? =
    when (this) {
        ConnectionBanner.None -> null
        ConnectionBanner.Lost -> BannerKind.Lost
        ConnectionBanner.Restored -> BannerKind.Restored
    }
