package com.roomplannerar.feature.arentry

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.model.GalleryItemKind
import kotlinx.coroutines.flow.first

private const val UNASKED_MILLIS = 500L

/**
 * [content] with the steps before AR over it. It gets `creating` (the create action shows progress) and `start`.
 * [onOpenAr] is called once, when every step is done.
 */
@Composable
fun ArEntryRoute(
    onOpenAr: (GalleryItemKind) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArEntryViewModel = hiltViewModel(),
    content: @Composable (creating: Boolean, start: (GalleryItemKind) -> Unit) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ArEntryEffects(viewModel, onOpenAr)
    if (uiState is ArEntryUiState.Installing) ServicesInstallation(viewModel)
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(ArEntryAction.Shown)
        onPauseOrDispose {}
    }
    val covered =
        uiState is ArEntryUiState.Blocked ||
            (uiState as? ArEntryUiState.Installing)?.retried != null ||
            uiState == ArEntryUiState.CameraExplanation
    Box(modifier.fillMaxSize()) {
        // Under a full screen the content is out of reach of a screen reader and a keyboard.
        val hidden =
            if (covered) Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false } else Modifier
        Box(Modifier.fillMaxSize().then(hidden)) {
            content(uiState == ArEntryUiState.Busy || uiState is ArEntryUiState.Installing) {
                viewModel.onAction(ArEntryAction.Start(it))
            }
        }
        ArEntryScreen(uiState, viewModel::onAction)
    }
}

/** Tied to this activity. A new one, after a recreation, comes here again once the user is back in it. */
@Composable
private fun ServicesInstallation(viewModel: ArEntryViewModel) {
    val activity = checkNotNull(LocalActivity.current)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, activity) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        viewModel.installServices(activity)
    }
}

/** The platform side of the steps: the camera status, the system request and the Settings page. */
@Composable
private fun ArEntryEffects(
    viewModel: ArEntryViewModel,
    onOpenAr: (GalleryItemKind) -> Unit,
) {
    val activity = checkNotNull(LocalActivity.current)
    val openAr by rememberUpdatedState(onOpenAr)
    var askedAt by rememberSaveable { mutableLongStateOf(0L) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Android does not say whether it showed the request. No person answers it this fast.
            val unasked = SystemClock.elapsedRealtime() - askedAt < UNASKED_MILLIS
            viewModel.onAction(ArEntryAction.CameraResult(activity.cameraFacts(), unasked))
        }
    LaunchedEffect(viewModel, activity) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ArEntryEffect.ReadCamera -> {
                    viewModel.onAction(ArEntryAction.CameraRead(activity.cameraFacts()))
                }

                ArEntryEffect.RequestCamera -> {
                    askedAt = SystemClock.elapsedRealtime()
                    request.launch(Manifest.permission.CAMERA)
                }

                ArEntryEffect.OpenSettings -> {
                    if (!activity.openAppSettings()) viewModel.onAction(ArEntryAction.SettingsNotOpened)
                }

                is ArEntryEffect.OpenAr -> {
                    openAr(effect.kind)
                }
            }
        }
    }
}

private fun Activity.openAppSettings(): Boolean =
    try {
        val page = Uri.fromParts("package", packageName, null)
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, page))
        true
    } catch (
        @Suppress("SwallowedException") failure: ActivityNotFoundException,
    ) {
        false
    }
