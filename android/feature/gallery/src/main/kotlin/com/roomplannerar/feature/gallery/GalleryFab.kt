package com.roomplannerar.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.Spacing

private val FabSize = 56.dp
private val FabIconSize = 24.dp
private val MenuMinWidth = 220.dp

/**
 * The "+" button with "Add new design" and "Add new scan". While [busy] is set it shows a spinner, does nothing and
 * is read as that text.
 */
@Composable
internal fun GalleryFab(
    @StringRes busy: Int?,
    onCreate: (GalleryItemKind) -> Unit,
    modifier: Modifier = Modifier,
    /** For previews of the open menu. */
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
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
        GalleryMenu(
            expanded = expanded && busy == null,
            onDismiss = { expanded = false },
            minWidth = MenuMinWidth,
            offset = DpOffset(0.dp, -Spacing.sm),
        ) {
            val choose = { kind: GalleryItemKind ->
                expanded = false
                onCreate(kind)
            }
            GalleryMenuRow(R.string.gallery_add_design, R.drawable.ic_weekend) { choose(GalleryItemKind.Design) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            GalleryMenuRow(R.string.gallery_add_scan, R.drawable.ic_view_in_ar) { choose(GalleryItemKind.Scan) }
        }
    }
}
