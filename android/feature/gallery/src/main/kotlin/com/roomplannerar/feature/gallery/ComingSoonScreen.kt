package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.banner.PublishTopBannerInset

/** Stands for the screens of later slices (gallery.md, 9). It has no state, so it needs no view model. */
@Composable
fun ComingSoonScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PublishTopBannerInset(inset = TopBarHeight)
    Column(modifier.fillMaxSize()) {
        Box(Modifier.heightIn(min = TopBarHeight).padding(horizontal = Spacing.sm), Alignment.CenterStart) {
            TextButton(onClick = onBack) {
                Text(
                    text = stringResource(R.string.gallery_back),
                    style = MaterialTheme.typography.titleMedium,
                    color = AppTheme.extraColors.textAction,
                )
            }
        }
        MessageState(
            title = stringResource(R.string.gallery_coming_soon_title),
            message = stringResource(R.string.gallery_coming_soon_message),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ComingSoonPreview() {
    RoomPlannerTheme { ComingSoonScreen(onBack = {}) }
}
