package com.roomplannerar.feature.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.text.shrinkToKeepWords

/** The page of a topic. The video and the steps between topics are the next part (KAN-95, tasks 4.3 and 4.4). */
@Composable
fun PlayerScreen(
    uiState: PlayerUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GuideScaffold(sectionName(uiState.section), onBack, modifier) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = uiState.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.shrinkToKeepWords().semantics { heading() },
            )
            Text(
                text = stringResource(R.string.guide_position, uiState.position, uiState.total),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
