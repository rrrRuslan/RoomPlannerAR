package com.roomplannerar.feature.gallery

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme

private val MenuElevation = 8.dp
private val MenuIconSize = 24.dp

/** The menus of the gallery: the "+" button and "More". */
@Composable
internal fun GalleryMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    minWidth: Dp,
    offset: DpOffset,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = minWidth),
        offset = offset,
        shape = MaterialTheme.shapes.medium,
        containerColor = AppTheme.extraColors.surfaceElevated,
        shadowElevation = MenuElevation,
        content = content,
    )
}

@Composable
internal fun GalleryMenuRow(
    @StringRes text: Int,
    @DrawableRes icon: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) },
        trailingIcon = { Icon(painterResource(icon), contentDescription = null, Modifier.size(MenuIconSize)) },
        enabled = enabled,
        onClick = onClick,
    )
}
