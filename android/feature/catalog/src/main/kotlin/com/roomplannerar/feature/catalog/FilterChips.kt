package com.roomplannerar.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.collections.immutable.ImmutableList

private val OutlineInset = 8.dp
private val CloseIcon = 16.dp
private const val VALUE_MARK = "\u0000"

/** The applied tags above the grid, pinned under the top bar (catalog.md, 3.1). */
@Composable
internal fun FilterChips(
    chips: ImmutableList<ChipUi>,
    onAction: (CategoryAction) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        chips.forEach { chip -> FilterChip(chip) { onAction(CategoryAction.RemoveChip(chip.typeId)) } }
    }
}

/** Only "×" does something; it speaks for the whole chip. */
@Composable
private fun FilterChip(
    chip: ChipUi,
    onRemove: () -> Unit,
) {
    val spoken = chip.value ?: pluralStringResource(R.plurals.catalog_a11y_tag_count, chip.count, chip.count)
    val description = stringResource(R.string.catalog_a11y_remove_filter, chip.typeName, spoken)
    val value = chip.value ?: stringResource(R.string.catalog_count, chip.count)
    // Where the template puts the value: the colour goes by that place, whatever the names contain.
    val template = stringResource(R.string.catalog_chip, chip.typeName, VALUE_MARK)
    val start = template.indexOf(VALUE_MARK)
    val typeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = AppTheme.extraColors.separatorTranslucent
    Row(
        modifier =
            Modifier
                .heightIn(min = MinTouchTarget)
                .drawBehind {
                    val inset = OutlineInset.toPx()
                    val height = size.height - inset * 2
                    drawRoundRect(
                        color = outline,
                        topLeft = Offset(0f, inset),
                        size = Size(size.width, height),
                        cornerRadius = CornerRadius(height / 2),
                        style = Stroke(1.dp.toPx()),
                    )
                }.padding(start = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text =
                buildAnnotatedString {
                    withStyle(SpanStyle(color = typeColor)) { append(template.substring(0, start)) }
                    append(value)
                    withStyle(SpanStyle(color = typeColor)) { append(template.substring(start + VALUE_MARK.length)) }
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            modifier =
                Modifier
                    .size(MinTouchTarget)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onRemove)
                    .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_catalog_close),
                contentDescription = null,
                modifier = Modifier.size(CloseIcon),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
