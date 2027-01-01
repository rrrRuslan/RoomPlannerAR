package com.roomplannerar.feature.roomscan

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing

private const val OVERLAY_ALPHA = 0.75f
private const val LARGE_FONT = 1.3f
private val NarrowScreen = 360.dp
private val PillWidth = 80.dp
private val MarkButton = 68.dp
private val LargeMarkButton = 96.dp
private val MarkButtonEdge = 6.dp
private val IconSize = 24.dp

/** The fill of everything that lies over the camera. */
internal val cameraOverlay: Color
    @Composable
    get() = MaterialTheme.colorScheme.background.copy(alpha = OVERLAY_ALPHA)

/** A large font or a narrow screen: what stands side by side goes one under another (room-scan.md, 10). */
@Composable
internal fun isLargeLayout(): Boolean {
    val density = LocalDensity.current
    val width =
        with(density) {
            LocalWindowInfo.current.containerSize.width
                .toDp()
        }
    return density.fontScale > LARGE_FONT || width < NarrowScreen
}

/** The round button over the camera. */
@Composable
internal fun RoundButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = cameraOverlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier.size(MinTouchTarget).semantics {
                role = Role.Button
                contentDescription = label
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(IconSize))
        }
    }
}

@Composable
internal fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    label: String = text,
    isPrimary: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isPrimary) MaterialTheme.colorScheme.primary else cameraOverlay,
        contentColor = MaterialTheme.colorScheme.run { if (isPrimary) onPrimary else onSurface },
        modifier =
            modifier.defaultMinSize(PillWidth, MinTouchTarget).semantics {
                role = Role.Button
                if (label != text) contentDescription = label
            },
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(IconSize))
            Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

/** "+" or the check mark. When it cannot mark it looks inactive, but a tap still tells why. */
@Composable
internal fun MarkButton(
    @DrawableRes icon: Int,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = if (isLargeLayout()) LocalDensity.current.fontScale.coerceAtLeast(1f) else 1f
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = cameraOverlay,
        modifier =
            modifier.size((MarkButton * scale).coerceAtMost(LargeMarkButton)).semantics {
                role = Role.Button
                contentDescription = label
                if (!isActive) disabled()
            },
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor =
                if (isActive) MaterialTheme.colorScheme.onPrimary else AppTheme.extraColors.textTertiary,
            modifier = Modifier.padding(MarkButtonEdge).fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, Modifier.size(IconSize))
            }
        }
    }
}

/** The one message over the camera; touches go through it. */
@Composable
internal fun MessagePlate(
    text: String,
    modifier: Modifier = Modifier,
    spoken: String = text,
) {
    Surface(
        color = cameraOverlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier =
            modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                if (spoken != text) contentDescription = spoken
            },
    ) {
        Text(
            text,
            Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun WideButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = true,
    enabled: Boolean = true,
    colors: ButtonColors = if (isPrimary) ButtonDefaults.buttonColors() else secondaryColors(),
    content: @Composable RowScope.() -> Unit = {
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    },
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        colors = colors,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        content = content,
    )
}

@Composable
private fun secondaryColors() =
    ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
    )

/** Two buttons of the same width; one under another, the main one on top, when the place is small. */
@Composable
internal fun ButtonPair(
    secondary: @Composable (Modifier) -> Unit,
    primary: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isLargeLayout()) {
        Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.sm)) {
            primary(Modifier)
            secondary(Modifier)
        }
    } else {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.md)) {
            secondary(Modifier.weight(1f))
            primary(Modifier.weight(1f))
        }
    }
}
