package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.R as CoreUiR

@Composable
internal fun EmptyTab(
    texts: TabTexts,
    formats: DeviceFormats,
    modifier: Modifier,
) {
    Column(modifier) {
        ItemCounter(0, formats, Modifier.padding(horizontal = Spacing.lg))
        MessageState(
            title = stringResource(texts.emptyTitle),
            message = stringResource(texts.emptyHint),
            iconRes = texts.icon,
        )
    }
}

@Composable
internal fun StorageError(
    texts: TabTexts,
    bottomPadding: Dp,
    onRetry: () -> Unit,
) {
    MessageState(
        modifier = Modifier.padding(bottom = bottomPadding),
        title = stringResource(R.string.gallery_error_title),
        message = stringResource(texts.error),
        actionLabel = stringResource(R.string.gallery_retry),
        onAction = onRetry,
        iconRes = CoreUiR.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
    )
}
