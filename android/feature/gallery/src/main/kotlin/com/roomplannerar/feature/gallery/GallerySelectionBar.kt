package com.roomplannerar.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.text.safePluralStringResource
import kotlin.math.max

private const val BACKGROUND_ALPHA = 0.75f
private val BarMinHeight = 56.dp

/** Takes the place of the tabs and "+" while items are being chosen. */
@Composable
internal fun GallerySelectionBar(
    count: Int,
    formats: DeviceFormats,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background.copy(alpha = BACKGROUND_ALPHA))) {
        HorizontalDivider(thickness = 1.dp, color = AppTheme.extraColors.separatorTranslucent)
        Layout(
            contents =
                listOf(
                    {
                        if (count > 0) {
                            Text(
                                text =
                                    safePluralStringResource(
                                        R.plurals.gallery_selected_count,
                                        count,
                                        formats.number(count.toLong()),
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    { DeleteAction(all = count == 0, onDelete) },
                ),
            modifier = Modifier.fillMaxWidth().heightIn(min = BarMinHeight).padding(horizontal = Spacing.sm),
        ) { (label, action), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val button = action.first().measure(loose)
            val text = label.firstOrNull()?.measure(loose)
            val width = constraints.maxWidth
            // The number is in the centre; if it would run into the action, the action goes under it.
            val stacked = text != null && text.width + 2 * button.width > width
            val content = if (stacked) text.height + button.height else max(button.height, text?.height ?: 0)
            val height = max(constraints.minHeight, content)
            layout(width, height) {
                if (stacked) {
                    text.place((width - text.width) / 2, (height - content) / 2)
                    button.place(width - button.width, (height - content) / 2 + text.height)
                } else {
                    text?.place((width - text.width) / 2, (height - text.height) / 2)
                    button.place(width - button.width, (height - button.height) / 2)
                }
            }
        }
    }
}

@Composable
private fun DeleteAction(
    all: Boolean,
    onDelete: () -> Unit,
) {
    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = MinTouchTarget)) {
        Text(
            text = stringResource(if (all) R.string.gallery_delete_all else R.string.gallery_delete),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
