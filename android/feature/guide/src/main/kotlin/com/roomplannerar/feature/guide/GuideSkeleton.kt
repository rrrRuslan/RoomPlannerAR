package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.pulse
import com.roomplannerar.core.ui.R as CoreUiR

private const val SKELETON_ROWS = 4
private val SkeletonTitleWidth = 80.dp
private val SkeletonTitleHeight = 20.dp

/** One node for the screen reader; no pulse when motion is reduced. */
@Composable
internal fun GuideSkeleton() {
    val loading = stringResource(CoreUiR.string.core_ui_loading)
    val pulse = if (rememberReduceMotion()) Modifier else Modifier.pulse()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(Spacing.lg)
                .clearAndSetSemantics { contentDescription = loading }
                .then(pulse),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val block =
            Modifier
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        Box(Modifier.width(SkeletonTitleWidth).height(SkeletonTitleHeight).then(block))
        repeat(SKELETON_ROWS) { Box(Modifier.fillMaxWidth().height(RowMinHeight).then(block)) }
    }
}
