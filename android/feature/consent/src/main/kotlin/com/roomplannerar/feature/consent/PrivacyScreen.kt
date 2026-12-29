package com.roomplannerar.feature.consent

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.TitleTopBar
import com.roomplannerar.core.ui.accessibility.focusOnEntryForScreenReader
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.snackbar.AppSnackbarHost
import com.roomplannerar.core.ui.text.shrinkToKeepWords

private const val LARGE_FONT_SCALE = 1.3f
private const val BANNER_SHIFT_MILLIS = 200
private val RowMinHeight = 56.dp
private val ContentBottom = 24.dp

/** `settings-guide-update.md`, section 1. */
@Composable
fun PrivacyScreen(
    uiState: PrivacyUiState,
    onAction: (PrivacyAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.privacy_title)
    val snackbar = remember { SnackbarHostState() }
    FailureMessage(uiState.failure, snackbar) { onAction(PrivacyAction.FailureShown) }
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .semantics { paneTitle = title },
    ) {
        Column(Modifier.fillMaxSize()) {
            var barHeight by remember { mutableStateOf(0.dp) }
            val density = LocalDensity.current
            TitleTopBar(
                title = title,
                backLabel = stringResource(R.string.privacy_back),
                onBack = { onAction(PrivacyAction.Back) },
                titleModifier = Modifier.focusOnEntryForScreenReader(),
                modifier = Modifier.onGloballyPositioned { barHeight = with(density) { it.size.height.toDp() } },
            )
            PublishTopBannerInset(barHeight)
            BelowBanner { Settings(uiState.on, onAction) }
        }
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** A banner that stays would cover the switch: the content moves below it. */
@Composable
private fun BelowBanner(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val bannerBottom = LocalTopBannerInset.current?.bannerBottom ?: 0.dp
    var top by remember { mutableStateOf(0.dp) }
    val shift by animateDpAsState(
        if (bannerBottom > 0.dp) (bannerBottom + Spacing.sm - top).coerceAtLeast(0.dp) else 0.dp,
        animationSpec = if (rememberReduceMotion()) snap() else tween(BANNER_SHIFT_MILLIS),
        label = "privacy-top",
    )
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { top = with(density) { it.positionInRoot().y.toDp() } }
            .padding(top = shift),
    ) { content() }
}

@Composable
private fun FailureMessage(
    failure: PrivacyFailure?,
    snackbar: SnackbarHostState,
    onShown: () -> Unit,
) {
    val message =
        when (failure) {
            PrivacyFailure.StillOn -> stringResource(R.string.privacy_save_failed_on)
            PrivacyFailure.StillOff -> stringResource(R.string.privacy_save_failed_off)
            null -> null
        }
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        // Short is 4 s, longer when the system asks for it for accessibility.
        snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        shown()
    }
}

@Composable
private fun Settings(
    on: Boolean,
    onAction: (PrivacyAction) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = ContentBottom),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SwitchRow(on) { onAction(PrivacyAction.Switch(it)) }
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Paragraph(stringResource(R.string.privacy_collected))
            Paragraph(stringResource(R.string.privacy_not_collected))
            Paragraph(stringResource(R.string.privacy_off_note))
        }
    }
}

/** The whole row is the switch, one node for the screen reader. With a large font the switch goes below. */
@Composable
private fun SwitchRow(
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val row =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = RowMinHeight)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
    val label: @Composable (Modifier) -> Unit = { placed ->
        Box(placed) {
            Text(
                text = stringResource(R.string.privacy_switch),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.shrinkToKeepWords(),
            )
        }
    }
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) {
        Column(row, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            label(Modifier.fillMaxWidth())
            Switch(checked = on, onCheckedChange = null)
        }
    } else {
        Row(
            row,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            label(Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.shrinkToKeepWords(),
    )
}

@Preview
@Composable
private fun PrivacyOnPreview() = RoomPlannerTheme { PrivacyScreen(PrivacyUiState(on = true), {}) }

@Preview
@Composable
private fun PrivacyOffPreview() = RoomPlannerTheme { PrivacyScreen(PrivacyUiState(on = false), {}) }

@Preview
@Composable
private fun PrivacyNotSavedPreview() =
    RoomPlannerTheme { PrivacyScreen(PrivacyUiState(on = true, failure = PrivacyFailure.StillOn), {}) }
