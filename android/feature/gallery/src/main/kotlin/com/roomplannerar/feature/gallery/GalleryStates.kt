package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.R as CoreUiR

private val NoResultsIconSize = 96.dp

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
    bottomPadding: PaddingValues,
    onRetry: () -> Unit,
) {
    MessageState(
        modifier = Modifier.padding(bottomPadding),
        title = stringResource(CoreUiR.string.core_ui_error_title),
        message = stringResource(texts.error),
        actionLabel = stringResource(R.string.gallery_retry),
        onAction = onRetry,
        iconRes = CoreUiR.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
    )
}

/** The counter and the message at the top, so that they fit above the keyboard. */
@Composable
internal fun NoResults(
    texts: TabTexts,
    itemCount: Int,
    formats: DeviceFormats,
    bottomPadding: PaddingValues,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ItemCounter(itemCount, formats, Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), matched = 0)
        Icon(
            painter = painterResource(R.drawable.ic_search_off),
            contentDescription = null,
            modifier = Modifier.padding(top = Spacing.lg).size(NoResultsIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(texts.noResults),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = Spacing.xxl, top = Spacing.lg, end = Spacing.xxl),
        )
        Text(
            text = stringResource(R.string.gallery_no_results_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = Spacing.xxl, top = Spacing.sm, end = Spacing.xxl),
        )
    }
}
