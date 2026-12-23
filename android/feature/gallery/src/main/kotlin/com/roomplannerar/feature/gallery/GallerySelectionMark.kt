package com.roomplannerar.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.Spacing

internal val SelectionMarkSize = 24.dp
private val CheckSize = 20.dp
private val MarkShape = RoundedCornerShape(4.dp)

/** The check box drawn on a card; the whole card is the touch target. */
@Composable
internal fun SelectionMark(
    selected: Boolean,
    borderColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(SelectionMarkSize)
                .then(
                    if (selected) {
                        Modifier.background(MaterialTheme.colorScheme.primary, MarkShape)
                    } else {
                        Modifier.border(Spacing.xxs, borderColor, MarkShape)
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(CheckSize),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
