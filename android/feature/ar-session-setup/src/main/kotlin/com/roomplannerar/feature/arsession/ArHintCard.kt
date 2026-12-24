package com.roomplannerar.feature.arsession

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.roomplannerar.core.designsystem.theme.Spacing

private val IllustrationHeight = 144.dp
private val IllustrationMinHeight = 64.dp
private val IconHeight = 48.dp
private val CardMaxWidth = 320.dp
private const val OVERLAY_ALPHA = 0.75f

/** The frame of the instruction that shows the phone over the grid, for reduced motion. */
private const val STILL_FRAME = 0.25f

/** The fill of the cards and buttons over the camera. */
val cameraOverlay: Color
    @Composable
    get() = MaterialTheme.colorScheme.background.copy(alpha = OVERLAY_ALPHA)

/**
 * A card over the camera: no buttons, touches go through unless the text has to scroll. When the space is short the
 * picture shrinks to 64dp, then goes away, then the text scrolls.
 */
@Composable
fun ArHintCard(
    card: ArCard,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    announce: Boolean = true,
) {
    Surface(
        color = cameraOverlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier =
            modifier
                .widthIn(max = CardMaxWidth)
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { if (announce) liveRegion = LiveRegionMode.Polite },
    ) {
        val full = if (card.picture == Picture.Illustration) IllustrationHeight else IconHeight
        PictureAboveText(
            picture = { if (card.picture != Picture.None) CardPicture(card, reduceMotion) },
            height = full,
            text = {
                val scroll = rememberScrollState()
                Text(
                    text = stringResource(card.text),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    // Only a text that does not fit takes touches.
                    modifier = Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0),
                )
            },
            modifier = Modifier.padding(Spacing.xl),
        )
    }
}

@Composable
private fun CardPicture(
    card: ArCard,
    reduceMotion: Boolean,
) {
    val image = card.image
    if (image == null) {
        val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.ar_initialization))
        val progress by animateLottieCompositionAsState(
            composition,
            isPlaying = !reduceMotion,
            iterations = LottieConstants.IterateForever,
        )
        LottieAnimation(composition, { if (reduceMotion) STILL_FRAME else progress }, Modifier.fillMaxSize())
    } else {
        val tint = if (card.picture == Picture.Colored) null else ColorFilter.tint(MaterialTheme.colorScheme.onSurface)
        Image(painterResource(image), contentDescription = null, colorFilter = tint, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun PictureAboveText(
    picture: @Composable () -> Unit,
    height: Dp,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(picture, text), modifier = modifier) { (pictures, texts), constraints ->
        val width = constraints.maxWidth
        val gap = if (pictures.isEmpty()) 0 else Spacing.lg.roundToPx()
        val wanted = texts.first().maxIntrinsicHeight(width)
        val left = if (constraints.hasBoundedHeight) constraints.maxHeight - wanted - gap else Int.MAX_VALUE
        val full = height.roundToPx()
        val smallest = minOf(full, IllustrationMinHeight.roundToPx())
        val size = if (pictures.isEmpty() || left < smallest) 0 else minOf(full, left)
        val space = if (size == 0) 0 else gap
        val room = constraints.copy(minWidth = width, minHeight = size, maxHeight = size)
        val image = if (size == 0) null else pictures.first().measure(room)
        val rest = if (constraints.hasBoundedHeight) constraints.maxHeight - size - space else constraints.maxHeight
        val words = texts.first().measure(constraints.copy(minHeight = 0, maxHeight = rest.coerceAtLeast(0)))
        layout(width, size + space + words.height) {
            image?.place(0, 0)
            words.place(0, size + space)
        }
    }
}
