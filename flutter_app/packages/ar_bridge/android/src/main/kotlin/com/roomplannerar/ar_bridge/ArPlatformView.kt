package com.roomplannerar.ar_bridge

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.roomplannerar.core.ar.view.ArSessionView
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

internal class ArViewFactory(
    private val session: ArSessionHandler,
    private val activity: () -> Activity?,
) : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(
        context: Context,
        viewId: Int,
        args: Any?,
    ): PlatformView = ArPlatformView(context, session, activity() as? LifecycleOwner)
}

/** `ArSessionView` of the open session, black without one. */
internal class ArPlatformView(
    context: Context,
    handler: ArSessionHandler,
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
            val session by handler.session.collectAsState()
            // A new session needs a new ARCore session.
            session?.let { key(it) { ArSessionView(it, Modifier.fillMaxSize()) } }
        }
    }

    override fun getView(): View = view

    override fun dispose() {
        view.disposeComposition()
        owner.destroy()
    }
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
