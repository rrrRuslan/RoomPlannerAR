package com.roomplannerar.feature.launch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.rememberReduceMotion

const val SPLASH_TAG = "launch_splash"

/**
 * Black branded splash (docs/design/screens/launch.md, section 1). The same black in both themes.
 * [onFinished] gets `true` when the splash ended by itself (a complete play) and `false` when skipped by a tap.
 */
@Composable
fun SplashScreen(
    firstLaunch: Boolean,
    onFinished: (fullyPlayed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = rememberReduceMotion(),
    animationAvailable: Boolean = true,
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.launch_transition))
    val playable = animationAvailable && composition != null
    val failed = !animationAvailable
    val currentOnFinished by rememberUpdatedState(onFinished)
    val label = stringResource(R.string.launch_splash_label)
    val skipLabel = stringResource(R.string.launch_splash_skip)
    var skip = modifier
    // First launch: no action at all. Repeat launches: a tap (and the TalkBack action "Skip") ends the splash.
    if (!firstLaunch) {
        skip =
            skip.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = skipLabel,
            ) { currentOnFinished(false) }
    }
    Box(
        modifier =
            skip
                .fillMaxSize()
                .background(
                    Color.Black,
                ).testTag(SPLASH_TAG)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            reduceMotion -> {
                StaticSplash(SplashTiming.REDUCE_MOTION_MILLIS, fade = true) { currentOnFinished(true) }
            }

            playable -> {
                AnimatedSplash(composition) { currentOnFinished(true) }
            }

            failed || composition == null -> {
                StaticSplash(SplashTiming.STATIC_FALLBACK_MILLIS, fade = false) {
                    currentOnFinished(SplashTiming.FALLBACK_COUNTS_AS_FULL_PLAY)
                }
            }
        }
    }
}

@Composable
private fun AnimatedSplash(
    composition: com.airbnb.lottie.LottieComposition?,
    onEnd: () -> Unit,
) {
    val progress by animateLottieCompositionAsState(composition, iterations = 1)
    LottieAnimation(composition = composition, progress = { progress }, modifier = Modifier.fillMaxSize())
    LaunchedEffect(composition, progress) { if (composition != null && progress >= 1f) onEnd() }
}

/**
 * The last frame of the animation (name and slogan) as a static image, without motion and without Lottie
 * (docs/design/screens/launch.md, section 1): the reduce-motion screen and the fallback look the same.
 */
@Composable
private fun StaticSplash(
    totalMillis: Int,
    fade: Boolean,
    onEnd: () -> Unit,
) {
    val alpha = remember { Animatable(if (fade) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (fade) {
            alpha.animateTo(1f, tween(SplashTiming.FADE_MILLIS, easing = LinearEasing))
            kotlinx.coroutines.delay((totalMillis - 2 * SplashTiming.FADE_MILLIS).toLong())
            alpha.animateTo(0f, tween(SplashTiming.FADE_MILLIS, easing = LinearEasing))
        } else {
            kotlinx.coroutines.delay(totalMillis.toLong())
        }
        onEnd()
    }
    Image(
        painter = painterResource(R.drawable.launch_splash_final),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().alpha(alpha.value),
    )
}

@Preview
@Composable
private fun SplashPreview() {
    RoomPlannerTheme { SplashScreen(firstLaunch = true, onFinished = {}, reduceMotion = true) }
}
