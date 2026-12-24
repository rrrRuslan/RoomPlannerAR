package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing

private val MoreMenuWidth = 250.dp

/** "More": the view switch and "Select Items". Inactive during loading and after a storage error. */
@Composable
internal fun GalleryMore(
    enabled: Boolean,
    grid: Boolean,
    canSelect: Boolean,
    onSelectItems: () -> Unit,
    onToggleView: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(
                painter = painterResource(R.drawable.ic_more_horiz),
                contentDescription = stringResource(R.string.gallery_more),
                tint = if (enabled) AppTheme.extraColors.textAction else AppTheme.extraColors.textTertiary,
            )
        }
        GalleryMenu(
            expanded = expanded && enabled,
            onDismiss = { expanded = false },
            minWidth = MoreMenuWidth,
            offset = DpOffset(-Spacing.sm, 0.dp),
        ) {
            GalleryMenuRow(
                text = if (grid) R.string.gallery_view_list else R.string.gallery_view_grid,
                icon = if (grid) R.drawable.ic_view_list else R.drawable.ic_grid_view,
            ) {
                expanded = false
                onToggleView()
            }
            GalleryMenuRow(R.string.gallery_select_items, R.drawable.ic_check_box, enabled = canSelect) {
                expanded = false
                onSelectItems()
            }
        }
    }
}
