package com.roomplannerar.core.ui.banner

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.R

private const val ANIMATION_MILLIS = 200
private val BannerStripeWidth = 4.dp
private val BannerIconSize = 24.dp
private val SlideDistance = 16.dp
private val ShadowColor = Color(0x33000000) // #000000 @20%: elevationFloating

/** One connection banner (no positioning). Not interactive: it has no click handlers and passes touches through. */
@Composable
fun ConnectionBanner(
    kind: BannerKind,
    modifier: Modifier = Modifier,
    overMedia: Boolean = false,
) {
    // Camera and video screens use the Dark palette regardless of the theme.
    if (overMedia) {
        RoomPlannerTheme(darkTheme = true) { BannerContent(kind, modifier) }
    } else {
        BannerContent(kind, modifier)
    }
}

@Composable
private fun BannerContent(
    kind: BannerKind,
    modifier: Modifier,
) {
    val accent: Color

    @DrawableRes val icon: Int
    val text: String
    when (kind) {
        BannerKind.Lost -> {
            accent = MaterialTheme.colorScheme.error
            icon = R.drawable.ic_wifi_off
            text = stringResource(R.string.core_ui_banner_connection_lost)
        }

        BannerKind.Restored -> {
            accent = AppTheme.extraColors.success
            icon = R.drawable.ic_check_circle
            text = stringResource(R.string.core_ui_banner_connection_restored)
        }
    }
    val shape = MaterialTheme.shapes.large
    var lineCount by remember { mutableIntStateOf(1) }
    // Icon is centred on the first line when the text takes more than two lines, otherwise on the banner.
    val firstLineHeight =
        with(LocalDensity.current) {
            MaterialTheme.typography.labelLarge.lineHeight
                .toDp()
        }
    val iconTopPadding = Spacing.md + ((firstLineHeight - BannerIconSize) / 2).coerceAtLeast(0.dp)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .shadow(Spacing.sm - Spacing.xs, shape, ambientColor = ShadowColor, spotColor = ShadowColor)
                .clip(shape)
                .background(AppTheme.extraColors.surfaceElevated)
                .background(AppTheme.extraColors.glass)
                // Announced by the screen reader on appearance without taking the focus.
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        // Min height 48dp first, then the intrinsic height: children are centred in a one-line banner.
        Row(modifier = Modifier.heightIn(min = MinTouchTarget).height(IntrinsicSize.Min)) {
            Box(Modifier.width(BannerStripeWidth).fillMaxHeight().background(accent))
            Spacer(Modifier.width(Spacing.lg))
            Icon(
                painter = painterResource(icon),
                contentDescription = null, // the text carries the meaning; the icon is a second, non-colour cue
                tint = accent,
                modifier =
                    Modifier
                        .align(if (lineCount > 2) Alignment.Top else Alignment.CenterVertically)
                        .padding(top = if (lineCount > 2) iconTopPadding else 0.dp)
                        .size(BannerIconSize),
            )
            Spacer(Modifier.width(Spacing.md))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                onTextLayout = { lineCount = it.lineCount },
                modifier =
                    Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                        .padding(top = Spacing.md, bottom = Spacing.md, end = Spacing.lg),
            )
        }
    }
}

/**
 * Overlay above the navigator: put it last in a `Box` that fills the window. It never takes touches.
 * Position: safe area top + published inset + 8dp, horizontal margins 16dp plus side safe areas.
 * [safeTop] defaults to the real safe area (status bar and display cutout).
 */
@Composable
fun ConnectionBannerHost(
    kind: BannerKind?,
    insets: TopBannerInsetState,
    modifier: Modifier = Modifier,
    safeTop: Dp = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding(),
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    // Keeps the last banner on screen while it animates out.
    val lastKind = remember { mutableStateOf(kind) }
    SideEffect { if (kind != null) lastKind.value = kind }
    val shownKind = kind ?: lastKind.value
    val density = LocalDensity.current
    val slidePx = with(density) { SlideDistance.roundToPx() }
    val easing = LinearOutSlowInEasing
    SideEffect { if (kind == null) insets.bannerBottom = 0.dp }
    Box(
        modifier =
            modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            ),
    ) {
        AnimatedVisibility(
            visible = kind != null,
            enter =
                fadeIn(tween(ANIMATION_MILLIS, easing = easing)) +
                    if (reduceMotion) {
                        androidx.compose.animation.EnterTransition.None
                    } else {
                        slideInVertically(
                            tween(ANIMATION_MILLIS, easing = easing),
                        ) {
                            -slidePx
                        }
                    },
            exit =
                fadeOut(tween(ANIMATION_MILLIS, easing = easing)) +
                    if (reduceMotion) {
                        androidx.compose.animation.ExitTransition.None
                    } else {
                        slideOutVertically(
                            tween(ANIMATION_MILLIS, easing = easing),
                        ) {
                            -slidePx
                        }
                    },
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = Spacing.lg, end = Spacing.lg, top = safeTop + insets.inset + Spacing.sm)
                    .onGloballyPositioned {
                        if (kind !=
                            null
                        ) {
                            insets.bannerBottom = with(density) { it.boundsInRoot().bottom.toDp() }
                        }
                    },
        ) {
            AnimatedContent(
                targetState = shownKind,
                transitionSpec = { fadeIn(tween(ANIMATION_MILLIS)) togetherWith fadeOut(tween(ANIMATION_MILLIS)) },
                label = "connection-banner",
            ) { shown ->
                shown?.let { ConnectionBanner(it, overMedia = insets.overMedia) }
            }
        }
    }
}

/** True when the user turned animations off in the system settings. */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Preview(showBackground = true)
@Composable
private fun LostPreview() {
    RoomPlannerTheme { ConnectionBanner(BannerKind.Lost, Modifier.padding(Spacing.lg)) }
}

@Preview(showBackground = true)
@Composable
private fun RestoredPreview() {
    RoomPlannerTheme { ConnectionBanner(BannerKind.Restored, Modifier.padding(Spacing.lg)) }
}
