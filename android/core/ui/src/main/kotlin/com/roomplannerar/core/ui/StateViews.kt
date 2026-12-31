package com.roomplannerar.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing

private val StateIconSize = 96.dp
private val StateMaxWidth = 400.dp
private val ButtonSpinnerSize = 20.dp

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.core_ui_loading)
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
    }
}

/**
 * Shared state layout (docs/design/screens/states-error-offline-loading.md): optional 96dp icon, title,
 * explanation, optional primary button, optional [hint] (live region) under the button. Scrolls at large font sizes.
 */
@Composable
fun MessageState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    @DrawableRes iconRes: Int? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    hint: String? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    actionLoading: Boolean = false,
    titleModifier: Modifier = Modifier,
    /** The state hangs under what is above it instead of standing in the middle. */
    alignTop: Boolean = false,
    /** False inside a list that scrolls by itself: the state is then as high as [modifier] makes it. */
    scrolls: Boolean = true,
) {
    val column: @Composable (Modifier) -> Unit = { placed ->
        Column(
            modifier = placed.padding(horizontal = Spacing.xxl, vertical = if (alignTop) Spacing.xxl else Spacing.xl),
            verticalArrangement = if (alignTop) Arrangement.Top else Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null, // decorative: the title carries the meaning
                    tint = iconTint,
                    modifier = Modifier.size(StateIconSize),
                )
                Spacer(Modifier.size(Spacing.lg))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = titleModifier.semantics { heading() },
            )
            if (message != null) {
                Spacer(Modifier.size(Spacing.sm))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.size(Spacing.xl))
                Button(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
                    enabled = !actionLoading,
                    colors =
                        if (actionLoading) {
                            // The button looks active while the retry feedback shows; the default disabled look
                            // stays for every other use of the component.
                            ButtonDefaults.buttonColors(
                                disabledContainerColor = MaterialTheme.colorScheme.primary,
                                disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                    modifier = Modifier.widthIn(max = StateMaxWidth).fillMaxWidth().heightIn(min = MinTouchTarget),
                ) {
                    if (actionLoading) {
                        val loadingLabel = stringResource(R.string.core_ui_loading)
                        // Visible feedback of a retry that cannot start (still offline), instead of the label.
                        CircularProgressIndicator(
                            modifier =
                                Modifier
                                    .size(ButtonSpinnerSize)
                                    .semantics { contentDescription = loadingLabel },
                            strokeWidth = ButtonSpinnerStroke,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(actionLabel, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(Modifier.size(if (alignTop) Spacing.xl else Spacing.md))
                Button(
                    onClick = onSecondaryAction,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                    modifier = Modifier.widthIn(max = StateMaxWidth).fillMaxWidth().heightIn(min = MinTouchTarget),
                ) {
                    Text(
                        secondaryActionLabel,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (hint != null) {
                Spacer(Modifier.size(Spacing.md))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
    if (scrolls) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            column(Modifier.heightIn(min = maxHeight).fillMaxWidth().verticalScroll(rememberScrollState()))
        }
    } else {
        column(modifier.fillMaxWidth())
    }
}

/** Connected, but the request failed. After «Retry» the screen shows Loading, then content or empty. */
@Composable
fun ErrorState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    scrolls: Boolean = true,
) {
    MessageState(
        title = stringResource(R.string.core_ui_error_title),
        message = stringResource(R.string.core_ui_error_message),
        actionLabel = stringResource(R.string.core_ui_retry),
        onAction = onRetry,
        iconRes = R.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
        modifier = modifier,
        scrolls = scrolls,
    )
}

/**
 * No connection. [stillOffline] is set by the screen after «Retry» was pressed while the connection is still missing:
 * the state stays and shows a visible (and announced) hint.
 */
@Composable
fun OfflineState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    stillOffline: Boolean = false,
    scrolls: Boolean = true,
) {
    MessageState(
        title = stringResource(R.string.core_ui_offline_title),
        message = stringResource(R.string.core_ui_offline_message),
        actionLabel = stringResource(R.string.core_ui_retry),
        onAction = onRetry,
        iconRes = R.drawable.ic_wifi_off,
        hint = if (stillOffline) stringResource(R.string.core_ui_still_offline) else null,
        modifier = modifier,
        scrolls = scrolls,
    )
}

@Preview(showBackground = true)
@Composable
private fun LoadingStatePreview() {
    RoomPlannerTheme { LoadingState() }
}

@Preview(showBackground = true)
@Composable
private fun ErrorStatePreview() {
    RoomPlannerTheme { ErrorState(onRetry = {}) }
}

@Preview(showBackground = true)
@Composable
private fun OfflineStatePreview() {
    RoomPlannerTheme { OfflineState(onRetry = {}) }
}

@Preview(showBackground = true)
@Composable
private fun OfflineStillOfflinePreview() {
    RoomPlannerTheme { OfflineState(onRetry = {}, stillOffline = true) }
}

private val ButtonSpinnerStroke = 2.dp
