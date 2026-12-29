package com.roomplannerar.core.ui.onetime

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.R
import com.roomplannerar.core.ui.accessibility.focusOnEntryForScreenReader
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.text.shrinkToKeepWords

private val BlockMaxWidth = 400.dp
private val ContentTop = 24.dp
private val ActionsBottom = 24.dp
private val RowIconSize = 24.dp
private const val PINNED_ACTIONS_LIMIT = 0.4f
private const val LARGE_FONT_SCALE = 1.3f
private const val BANNER_SHIFT_MILLIS = 200

/** The corner of the logo tile, in percent of its side. */
private const val LOGO_CORNER_PERCENT = 22

/**
 * The layout of the consent request, the intro and the usage tips (`onboarding-and-consent.md`, section 2): the
 * content in the middle, or scrolling when it does not fit; the actions pinned at the bottom unless they would take
 * more than 40 % of the screen; everything below the connection banner while it is up.
 */
@Composable
fun OneTimeScreen(
    paneTitle: String,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    PublishTopBannerInset(0.dp)
    val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bannerBottom = LocalTopBannerInset.current?.bannerBottom ?: 0.dp
    val target: Dp = if (bannerBottom > 0.dp) maxOf(safeTop, bannerBottom + Spacing.sm) else safeTop
    val top by animateDpAsState(
        target,
        animationSpec = if (rememberReduceMotion()) snap() else tween(BANNER_SHIFT_MILLIS),
        label = "one-time-top",
    )
    val block: @Composable () -> Unit = {
        Column(
            Modifier.widthIn(max = BlockMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = actions,
        )
    }
    SubcomposeLayout(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .semantics { this.paneTitle = paneTitle }
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            ).padding(top = top),
    ) { constraints ->
        // Measured aside, never placed: whether the actions stay at the bottom depends on their height.
        val sides = (Spacing.xxl * 2).roundToPx()
        val actionsHeight =
            subcompose("probe") { Box(Modifier.clearAndSetSemantics {}) { block() } }
                .first()
                .measure(Constraints(maxWidth = (constraints.maxWidth - sides).coerceAtLeast(0)))
                .height
        val pinned = actionsHeight <= constraints.maxHeight * PINNED_ACTIONS_LIMIT
        val body = subcompose("body") { Body(pinned, block, content) }.first().measure(constraints)
        layout(body.width, body.height) { body.place(0, 0) }
    }
}

@Composable
private fun Body(
    pinned: Boolean,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = Spacing.xxl, vertical = ContentTop),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    Modifier.widthIn(max = BlockMaxWidth).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
                if (!pinned) {
                    Spacer(Modifier.height(Spacing.lg))
                    actions()
                }
            }
        }
        if (pinned) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.xxl, end = Spacing.xxl, top = Spacing.lg, bottom = ActionsBottom),
                contentAlignment = Alignment.Center,
            ) { actions() }
        }
    }
}

/** The mark of the product on its light tile, in both themes; it does not grow with the font. Decorative. */
@Composable
fun ProductLogo(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(R.drawable.product_logo),
        contentDescription = null,
        modifier = modifier.size(size).clip(RoundedCornerShape(LOGO_CORNER_PERCENT)),
    )
}

/** The heading of a one-time screen; the screen reader starts on it. */
@Composable
fun OneTimeTitle(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier.focusOnEntryForScreenReader().semantics { heading() }.shrinkToKeepWords(),
    )
}

/** An icon with its sentence; with a large font the icon stands above it. */
@Composable
fun OneTimeRow(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    val image: @Composable () -> Unit = {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(RowIconSize),
        )
    }
    val sentence: @Composable (Modifier) -> Unit = {
        Box(it) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.shrinkToKeepWords(),
            )
        }
    }
    val node = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) {
        Column(node, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            image()
            sentence(Modifier.fillMaxWidth())
        }
    } else {
        Row(node, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            image()
            sentence(Modifier.weight(1f))
        }
    }
}

/** A full-width action. [primary] is the yellow one; the others look the same as each other. */
@Composable
fun OneTimeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
) {
    val colors =
        if (primary) {
            ButtonDefaults.buttonColors()
        } else {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            )
        }
    Button(
        onClick = onClick,
        colors = colors,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
        modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
    ) {
        Box {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.shrinkToKeepWords(),
            )
        }
    }
}
