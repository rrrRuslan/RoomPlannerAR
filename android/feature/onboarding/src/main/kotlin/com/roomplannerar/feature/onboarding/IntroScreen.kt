package com.roomplannerar.feature.onboarding

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.onetime.OneTimeButton
import com.roomplannerar.core.ui.onetime.OneTimeRow
import com.roomplannerar.core.ui.onetime.OneTimeScreen
import com.roomplannerar.core.ui.onetime.OneTimeTitle
import com.roomplannerar.core.ui.onetime.ProductLogo

private val LogoSize = 96.dp

/** `onboarding-and-consent.md`, section 4. It needs no network and asks for no permission. */
@Composable
fun IntroScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.intro_title)
    OneTimeScreen(
        paneTitle = title,
        modifier = modifier,
        actions = { OneTimeButton(stringResource(R.string.onboarding_continue), onContinue) },
    ) {
        ProductLogo(LogoSize)
        Spacer(Modifier.height(Spacing.xl))
        OneTimeTitle(title, MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(Spacing.xl))
        OneTimeRow(R.drawable.ic_onboarding_weekend, stringResource(R.string.intro_point_place))
        Spacer(Modifier.height(Spacing.lg))
        OneTimeRow(R.drawable.ic_onboarding_grid, stringResource(R.string.intro_point_browse))
        Spacer(Modifier.height(Spacing.lg))
        OneTimeRow(R.drawable.ic_onboarding_bookmark, stringResource(R.string.intro_point_save))
    }
}

@Preview
@Composable
private fun IntroPreview() = RoomPlannerTheme { IntroScreen({}) }
