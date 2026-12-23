package com.roomplannerar.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing

private val FabSize = 56.dp
private val FabIconSize = 24.dp
private val MenuMinWidth = 220.dp
private val MenuElevation = 8.dp

/**
 * The "+" button with "Add new design" and "Add new scan". While [busy] is set it shows a spinner, does nothing and
 * is read as that text.
 */
@Composable
internal fun GalleryFab(
    @StringRes busy: Int?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(busy ?: R.string.gallery_add)
    Box(modifier) {
        Box(
            modifier =
                Modifier
                    .size(FabSize)
                    .dropShadow(CircleShape, FloatingShadow)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(enabled = busy == null, role = Role.Button) { expanded = true }
                    .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            val tint = MaterialTheme.colorScheme.onPrimary
            if (busy != null) {
                CircularProgressIndicator(Modifier.size(FabIconSize), color = tint, strokeWidth = Spacing.xxs)
            } else {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = tint)
            }
        }
        DropdownMenu(
            expanded = expanded && busy == null,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = MenuMinWidth),
            offset = DpOffset(0.dp, -Spacing.sm),
            shape = MaterialTheme.shapes.medium,
            containerColor = AppTheme.extraColors.surfaceElevated,
            shadowElevation = MenuElevation,
        ) {
            val choose = {
                expanded = false
                onOpen()
            }
            MenuRow(R.string.gallery_add_design, R.drawable.ic_weekend, choose)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MenuRow(R.string.gallery_add_scan, R.drawable.ic_view_in_ar, choose)
        }
    }
}

@Composable
private fun MenuRow(
    text: Int,
    icon: Int,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) },
        trailingIcon = { Icon(painterResource(icon), contentDescription = null, Modifier.size(FabIconSize)) },
        onClick = onClick,
    )
}
