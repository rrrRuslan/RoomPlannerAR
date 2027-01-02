package com.roomplannerar.feature.arsession

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.feature.arsession.editor.ArEditorAction
import com.roomplannerar.feature.arsession.editor.ArEditorLostScreen
import com.roomplannerar.feature.arsession.editor.ArEditorScreen
import com.roomplannerar.feature.arsession.editor.ArEditorUiState
import com.roomplannerar.feature.arsession.editor.DiscardDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HINT_MILLIS = 1_000L
private const val REPEAT_HINT_MILLIS = 5_000L
private const val READY_MILLIS = 3_000L
private const val CROSSFADE_MILLIS = 150
private const val REDUCED_MILLIS = 100
private const val STARTING_MILLIS = 200
private const val SUCCESS_MILLIS = 200
private const val SUCCESS_SCALE = 0.9f
private val ReticleSize = 24.dp
private val ReticleStroke = 2.dp
private val ReticleContour = 1.dp
private val CardMargin = 48.dp
private val GradientExtra = 24.dp

/**
 * The AR screen of a new design: the steps of the setup and then the editor. [camera] is the place for the camera
 * picture with the scene; the screen knows nothing about the session and keeps only the timing of its own messages.
 * [startView] is the picture of `ArSession.startViewSnapshot`. A [covered] screen keeps the camera only.
 */
@Composable
fun ArSessionScreen(
    uiState: ArSessionState,
    onAction: (ArSessionAction) -> Unit,
    modifier: Modifier = Modifier,
    editor: ArEditorUiState = ArEditorUiState(),
    onEditorAction: (ArEditorAction) -> Unit = {},
    startView: () -> ByteArray? = { null },
    covered: Boolean = false,
    camera: @Composable () -> Unit = {},
) {
    val inEditor = (uiState as? ArSessionState.Running)?.setup == SceneSetupState.ReadyForPlacement
    val failed = uiState is ArSessionState.Failed
    SystemBack(uiState, enabled = !covered, onAction, onEditorAction)
    PublishTopBannerInset(0.dp, overMedia = !failed)

    // Kept here, so that the message does not come back after the catalog.
    var readyShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(inEditor) {
        if (inEditor && !readyShown) {
            delay(READY_MILLIS)
            readyShown = true
        }
        if (!inEditor) readyShown = false
    }

    Box(modifier.fillMaxSize()) {
        // Always composed, at the bottom: the view gets the first camera image, which ends "Starting". It releases
        // the camera by the state of the session.
        Box(Modifier.fillMaxSize().clearAndSetSemantics {}) { camera() }
        if (covered) return@Box
        Crossfade(uiState.screen(), animationSpec = tween(STARTING_MILLIS), label = "screen") { screen ->
            when (screen) {
                Screen.Failed -> {
                    val error = (uiState as? ArSessionState.Failed)?.error
                    if (error != null) {
                        ArFailureScreen(error, { onAction(ArSessionAction.Retry) }, { onAction(ArSessionAction.Close) })
                    }
                }

                Screen.Starting -> {
                    Box(Modifier.fillMaxSize()) {
                        ArStartingScreen()
                        Box(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().controls()) {
                            ArControls(center = null, skip = null, onAction)
                        }
                    }
                }

                Screen.Camera -> {
                    val state = uiState as? ArSessionState.Running
                    if (state?.setup == SceneSetupState.ReadyForPlacement) {
                        EditorOverlay(state.tracking, editor, onEditorAction, startView, readyMessage = !readyShown)
                    } else if (state != null) {
                        CameraOverlay(state, onAction)
                    }
                }
            }
        }
        if (editor.discardDialog) DiscardDialog(onEditorAction)
    }
}

/** What lies over the camera in the editor; limited tracking hides the editor. */
@Composable
private fun EditorOverlay(
    tracking: ArTracking,
    editor: ArEditorUiState,
    onAction: (ArEditorAction) -> Unit,
    startView: () -> ByteArray?,
    readyMessage: Boolean,
) {
    val hint = heldHint(tracking.hint())
    val reduceMotion = rememberReduceMotion()
    Box(Modifier.fillMaxSize()) {
        StatusBarShade()
        if (hint == null) {
            // The tips come after "Your scene is ready" is gone.
            ArEditorScreen(if (readyMessage) editor.copy(tip = null) else editor, onAction) {
                CardChange(ArCard.SceneReady.takeIf { readyMessage }, reduceMotion)
            }
        } else {
            ArEditorLostScreen(startView, { onAction(ArEditorAction.Cancel) }) { CardChange(hint, reduceMotion) }
        }
    }
}

/** The system back does what the button on screen does; after a failure that is "Close". */
@Composable
private fun SystemBack(
    uiState: ArSessionState,
    enabled: Boolean,
    onAction: (ArSessionAction) -> Unit,
    onEditorAction: (ArEditorAction) -> Unit,
) {
    BackHandler(enabled) {
        val running = uiState as? ArSessionState.Running
        when {
            uiState is ArSessionState.Failed -> onAction(ArSessionAction.Close)
            running?.setup != SceneSetupState.ReadyForPlacement -> onAction(ArSessionAction.Cancel)
            running.tracking == ArTracking.NORMAL -> onEditorAction(ArEditorAction.Back)
            else -> onEditorAction(ArEditorAction.Cancel)
        }
    }
}

private enum class Screen { Starting, Camera, Failed }

private fun ArSessionState.screen() =
    when (this) {
        ArSessionState.Starting -> Screen.Starting
        is ArSessionState.Running -> Screen.Camera
        is ArSessionState.Failed -> Screen.Failed
    }

private fun Modifier.controls() = padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm)

/** What lies over the camera during the setup of the scene. */
@Composable
private fun CameraOverlay(
    state: ArSessionState.Running,
    onAction: (ArSessionAction) -> Unit,
) {
    val layout = layoutOf(state, heldHint(state.tracking.hint()), readyMessage = false)
    val largeFont = LocalDensity.current.fontScale > LARGE_FONT
    val reduceMotion = rememberReduceMotion()

    Box(Modifier.fillMaxSize()) {
        StatusBarShade()
        // A card in the middle would let the reticle show through it.
        if (state.setup is SceneSetupState.Scanning && layout.card == null) Reticle(Modifier.align(Alignment.Center))
        // The card has what the controls leave, so it never lies over them.
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            val margin = if (largeFont) Spacing.lg else CardMargin
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = margin, vertical = Spacing.lg),
                Alignment.Center,
            ) {
                CardChange(layout.card, reduceMotion)
            }
            ArControls(layout.center, layout.skip, onAction, Modifier.controls())
        }
    }
}

/** One card replaces another by a fade; "Success" also grows into place, unless motion is reduced. */
@Composable
private fun CardChange(
    card: ArCard?,
    reduceMotion: Boolean,
) {
    val announce = announces(card)
    AnimatedContent(
        targetState = card,
        contentAlignment = Alignment.Center,
        transitionSpec = {
            val success = targetState == ArCard.Success && !reduceMotion
            val millis =
                when {
                    reduceMotion -> REDUCED_MILLIS
                    success -> SUCCESS_MILLIS
                    else -> CROSSFADE_MILLIS
                }
            val fade = fadeIn(tween(millis))
            val enter = if (success) fade + scaleIn(tween(millis), initialScale = SUCCESS_SCALE) else fade
            (enter togetherWith fadeOut(tween(millis))) using null
        },
        label = "card",
    ) { shown ->
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            if (shown != null) ArHintCard(shown, reduceMotion = reduceMotion, announce = announce)
        }
    }
}

/** A hint stays for at least a second, even when tracking is back sooner. */
@Composable
private fun heldHint(hint: ArCard?): ArCard? {
    var shown by remember { mutableStateOf(hint) }
    var expired by remember(shown) { mutableStateOf(shown == null) }
    LaunchedEffect(shown) {
        delay(HINT_MILLIS)
        expired = true
    }
    SideEffect { if (expired) shown = hint }
    return if (expired) hint else shown
}

/** The same tracking hint that comes back within five seconds is not read out again. */
@Composable
private fun announces(card: ArCard?): Boolean {
    val recent = remember { mutableStateSetOf<ArCard>() }
    val scope = rememberCoroutineScope()
    val announce = remember(card) { card !in recent }
    LaunchedEffect(card) {
        if (card in trackingHints && announce && card != null) {
            recent += card
            scope.launch {
                delay(REPEAT_HINT_MILLIS)
                recent -= card
            }
        }
    }
    return announce
}

private val trackingHints = setOf(ArCard.MovePhone, ArCard.SlowDown, ArCard.TurnOnLights, ArCard.MoreDetail)

/** Light status bar icons over the camera, and a shade under them. */
@Composable
private fun StatusBarShade() {
    val view = LocalView.current
    val window = LocalActivity.current?.window
    // Keyed by the whole configuration: on every change of it the activity sets the icons again, under this screen.
    val configuration = LocalConfiguration.current
    DisposableEffect(window, view, configuration) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        // Back to what the theme of this moment asks for, not to what was there on entry.
        onDispose {
            val night = view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            bars?.isAppearanceLightStatusBars = night != Configuration.UI_MODE_NIGHT_YES
        }
    }
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val shade = Brush.verticalGradient(listOf(MaterialTheme.colorScheme.scrim, Color.Transparent))
    Box(Modifier.fillMaxWidth().height(top + GradientExtra).background(shade))
}

/** The point the scan goes by; decoration for the eyes only. */
@Composable
private fun Reticle(modifier: Modifier = Modifier) {
    val ring = AppTheme.extraColors.onImage
    val contour = MaterialTheme.colorScheme.scrim
    Canvas(modifier.size(ReticleSize)) {
        val line = ReticleStroke.toPx()
        val edge = ReticleContour.toPx()
        drawCircle(contour, radius = size.minDimension / 2 - (line + edge) / 2, style = Stroke(line + 2 * edge))
        drawCircle(ring, radius = size.minDimension / 2 - (line + edge) / 2, style = Stroke(line))
    }
}
