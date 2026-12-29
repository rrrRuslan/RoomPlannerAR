package com.roomplannerar.feature.guide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.R as CoreUiR

private const val FADE_MILLIS = 150
private val SpinnerSize = 32.dp
private val SpinnerPlate = 48.dp
private val PlayButtonSize = 64.dp
private val PlayIconSize = 32.dp
private val CornerButtonSize = 48.dp
private val CornerIconSize = 24.dp
private val FailureIconSize = 48.dp

/**
 * The window of the video. [video] is null for a page that is not current: an empty window. The size does not follow
 * the video; the picture is fitted inside, whatever its proportions. A failure makes the window grow to its texts.
 */
@Composable
internal fun VideoWindow(
    title: String,
    video: VideoUiState?,
    isLast: Boolean,
    onAction: (PlayerAction) -> Unit,
    picture: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    /** False where there is no full screen, as in onboarding. */
    fullScreen: Boolean = true,
) {
    val frame =
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    when {
        video == null -> {
            Box(frame)
        }

        video.failure != null -> {
            Box(frame, contentAlignment = Alignment.Center) { Failure(video.failure, onAction) }
        }

        else -> {
            Box(frame) {
                picture(Modifier.matchParentSize())
                TouchArea(title, video, onAction)
                if (video.spinner) Spinner(video.hasFrame)
                Controls(video, fullScreen && (!video.ended || isLast), onAction)
            }
        }
    }
}

/** A touch shows or hides the controls; the screen reader's activation plays and pauses. */
@Composable
private fun BoxScope.TouchArea(
    title: String,
    video: VideoUiState,
    onAction: (PlayerAction) -> Unit,
) {
    val label = stringResource(R.string.guide_video_label, title)
    val value =
        stringResource(
            when {
                video.spinner -> CoreUiR.string.core_ui_loading
                video.ended -> R.string.guide_video_ended
                video.playing -> R.string.guide_video_playing
                else -> R.string.guide_video_paused
            },
        )
    val send by rememberUpdatedState(onAction)
    Box(
        Modifier
            .matchParentSize()
            .pointerInput(Unit) { detectTapGestures { send(PlayerAction.Tap) } }
            .semantics {
                contentDescription = label
                stateDescription = value
                onClick {
                    send(PlayerAction.TogglePlayback)
                    true
                }
            },
    )
}

@Composable
private fun BoxScope.Spinner(overFrame: Boolean) {
    // In the middle of the video the spinner stands on a shade; "Pause" comes with a touch.
    val shade = MaterialTheme.colorScheme.scrim
    val plate = if (overFrame) Modifier.background(shade, CircleShape) else Modifier
    Box(Modifier.align(Alignment.Center).size(SpinnerPlate).then(plate), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(SpinnerSize), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun BoxScope.Controls(
    video: VideoUiState,
    fullScreen: Boolean,
    onAction: (PlayerAction) -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val fade = tween<Float>(if (reduceMotion) 0 else FADE_MILLIS)
    AnimatedVisibility(
        visible = video.controlsVisible,
        enter = fadeIn(fade),
        exit = fadeOut(fade),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(Modifier.fillMaxSize()) {
            val (icon, label) =
                when {
                    video.ended -> R.drawable.ic_guide_replay to R.string.guide_replay
                    video.playing -> R.drawable.ic_guide_pause to R.string.guide_pause
                    else -> R.drawable.ic_guide_play to R.string.guide_play
                }
            RoundButton(icon, label, PlayButtonSize, PlayIconSize, Modifier.align(Alignment.Center)) {
                onAction(PlayerAction.TogglePlayback)
            }
            // At the end of a topic that is not the last one there is nothing to watch in full screen any more.
            if (video.hasFrame && fullScreen) {
                RoundButton(
                    R.drawable.ic_guide_fullscreen,
                    R.string.guide_full_screen,
                    CornerButtonSize,
                    CornerIconSize,
                    Modifier.align(Alignment.BottomEnd).padding(Spacing.sm),
                ) { onAction(PlayerAction.FullScreen) }
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: Int,
    label: Int,
    size: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(size).background(AppTheme.extraColors.imageScrim, CircleShape),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            tint = AppTheme.extraColors.onImage,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun Failure(
    failure: VideoFailure,
    onAction: (PlayerAction) -> Unit,
) {
    val offline = failure is VideoFailure.Offline
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            painter = painterResource(if (offline) CoreUiR.drawable.ic_wifi_off else CoreUiR.drawable.ic_warning),
            contentDescription = null,
            tint = if (offline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(FailureIconSize),
        )
        FailureText(
            stringResource(if (offline) CoreUiR.string.core_ui_offline_title else CoreUiR.string.core_ui_error_title),
            title = true,
        )
        FailureText(
            stringResource(
                if (offline) CoreUiR.string.core_ui_offline_message else CoreUiR.string.core_ui_error_message,
            ),
        )
        Button(
            onClick = { onAction(PlayerAction.Retry) },
            shape = MaterialTheme.shapes.large,
            contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
            modifier = Modifier.heightIn(min = MinTouchTarget),
        ) {
            Text(stringResource(CoreUiR.string.core_ui_retry), style = MaterialTheme.typography.titleMedium)
        }
        if (failure is VideoFailure.Offline && failure.stillOffline) {
            FailureText(stringResource(CoreUiR.string.core_ui_still_offline))
        }
    }
}

@Composable
private fun FailureText(
    text: String,
    title: Boolean = false,
) {
    Text(
        text = text,
        style = if (title) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = if (title) Modifier.semantics { heading() } else Modifier,
    )
}
