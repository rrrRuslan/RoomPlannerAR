package com.roomplannerar.feature.onboarding

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.onetime.OneTimeButton
import com.roomplannerar.core.ui.onetime.OneTimeRow
import com.roomplannerar.core.ui.onetime.OneTimeScreen
import com.roomplannerar.core.ui.onetime.OneTimeTitle

/** `onboarding-and-consent.md`, section 6: the same on every device, one action, no checkbox. */
@Composable
fun TipsScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.tips_title)
    OneTimeScreen(
        paneTitle = title,
        modifier = modifier,
        actions = { OneTimeButton(stringResource(R.string.onboarding_continue), onContinue) },
    ) {
        OneTimeTitle(title, MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(Spacing.xl))
        OneTimeRow(R.drawable.ic_onboarding_lightbulb, stringResource(R.string.tips_light))
        Spacer(Modifier.height(Spacing.lg))
        OneTimeRow(R.drawable.ic_onboarding_visibility, stringResource(R.string.tips_obstacles))
    }
}

@Preview
@Composable
private fun TipsPreview() = RoomPlannerTheme { TipsScreen({}) }
