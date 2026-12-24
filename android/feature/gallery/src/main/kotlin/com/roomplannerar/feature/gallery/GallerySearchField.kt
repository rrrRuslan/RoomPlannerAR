package com.roomplannerar.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing

private val VisibleInset = 6.dp
private val SearchIconSize = 20.dp

/** The search field: 36dp visible, 48dp to touch; inactive while there is nothing to search. */
@Composable
internal fun GallerySearchField(
    field: TextFieldState,
    enabled: Boolean,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val secondary =
        if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else AppTheme.extraColors.textTertiary
    BasicTextField(
        state = field,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .heightIn(min = MinTouchTarget)
                .onFocusChanged { onFocusChange(it.isFocused) },
        enabled = enabled,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        // Names are searched as typed: the keyboard must not rewrite the query.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        // The keyboard goes away, the query stays.
        onKeyboardAction = { focus.clearFocus() },
        decorator =
            TextFieldDecorator { text ->
                Box(Modifier.heightIn(min = MinTouchTarget), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .padding(vertical = VisibleInset)
                            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.padding(horizontal = Spacing.sm).size(SearchIconSize),
                            tint = secondary,
                        )
                        // The field grows with a large font and keeps its margins.
                        Box(Modifier.weight(1f).padding(vertical = VisibleInset)) {
                            if (field.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.gallery_search),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = secondary,
                                )
                            }
                            text()
                        }
                        if (enabled && field.text.isNotEmpty()) {
                            IconButton(onClick = { field.clearText() }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cancel),
                                    contentDescription = stringResource(R.string.gallery_clear_search),
                                    modifier = Modifier.size(SearchIconSize),
                                    tint = secondary,
                                )
                            }
                        }
                    }
                }
            },
    )
}
