package com.roomplannerar.ar_bridge

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.roomplannerar.core.ar.scan.RoomScan
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.RoomScanView
import com.roomplannerar.core.ar.view.ArSessionView
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

internal class ArViewFactory(
    private val session: ArSessionHandler,
    private val scan: RoomScanHandler,
    private val activity: () -> Activity?,
) : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(
        context: Context,
        viewId: Int,
        args: Any?,
    ): PlatformView = ArPlatformView(context, session, scan, activity() as? LifecycleOwner)
}

/** `RoomScanView` of the open room scan, else `ArSessionView` of the open session, black without both. */
internal class ArPlatformView(
    context: Context,
    sessions: ArSessionHandler,
    scans: RoomScanHandler,
    activity: LifecycleOwner?,
) : PlatformView {
    private val owner = ComposeOwner(activity)
    private val view = ComposeView(context)

    init {
        view.setBackgroundColor(Color.BLACK)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        // Compose looks for the lifecycle at the root of the window, where FlutterActivity has none.
        @OptIn(ExperimentalComposeUiApi::class)
        view.setParentCompositionContext(view.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle))
        view.setContent {
            val session by sessions.session.collectAsState()
            val scan by scans.scan.collectAsState()
            val open = scan
            // A new session or scan needs a new ARCore session.
            if (open != null) {
                key(open) { OpenScan(open, scans) }
            } else {
                session?.let { key(it) { ArSessionView(it, Modifier.fillMaxSize()) } }
            }
        }
    }

    override fun getView(): View = view

    override fun dispose() {
        view.disposeComposition()
        owner.destroy()
    }
}

/** The preview of the result is Flutter and needs no camera. */
@Composable
private fun OpenScan(
    scan: RoomScan,
    handler: RoomScanHandler,
) {
    val state by scan.state.collectAsState()
    val style by handler.labels.collectAsState()
    val labels = remember(style) { style.toLabels() }
    if (state !is RoomScanState.Finished) RoomScanView(scan, labels, Modifier.fillMaxSize())
}

/** What Compose expects from an activity: `FlutterActivity` has only a lifecycle. */
private class ComposeOwner(
    private val activity: LifecycleOwner?,
) : SavedStateRegistryOwner,
    LifecycleEventObserver {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    init {
        savedState.performRestore(null)
        activity?.lifecycle?.addObserver(this)
    }

    override fun onStateChanged(
        source: LifecycleOwner,
        event: Lifecycle.Event,
    ) = registry.handleLifecycleEvent(event)

    fun destroy() {
        activity?.lifecycle?.removeObserver(this)
        if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED
    }
}
