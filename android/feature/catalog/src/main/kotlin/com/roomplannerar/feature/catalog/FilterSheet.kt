@file:Suppress("TooManyFunctions") // one composable per part of the sheet

package com.roomplannerar.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import kotlinx.coroutines.launch

private val TagIcon = 24.dp
private val CheckBoxSize = 24.dp
private val CheckIcon = 16.dp
private val CheckShape = RoundedCornerShape(4.dp)

/** Where the sheet was when the last touch of it began. */
@OptIn(ExperimentalMaterial3Api::class)
private class DragStart {
    private var state: SheetState? = null
    private var offset = 0f

    fun start(sheet: SheetState) {
        state = sheet
        offset = sheet.requireOffset()
    }

    fun moved(): Boolean = state?.let { it.requireOffset() > offset + 1f } == true
}

/** The bottom sheet of the filter. It works on a draft: the grid changes after "Show (N)" only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(
    sheet: FilterSheetUi,
    onAction: (CategoryAction) -> Unit,
) {
    val onTypePage by rememberUpdatedState(sheet.type != null)
    val currentOnAction by rememberUpdatedState(onAction)
    val drag = remember(sheet.type) { DragStart() }
    val currentDrag by rememberUpdatedState(drag)
    val state =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            // On the page of a type a swipe returns to the main page instead of closing. A tap on the scrim asks
            // the same question and closes: it is told apart by the sheet not having been moved.
            confirmValueChange = { value ->
                val stays = value == SheetValue.Hidden && onTypePage && currentDrag.moved()
                if (stays) currentOnAction(CategoryAction.DiscardType)
                !stays
            },
        )
    // Both the handle and the content report where a touch found the sheet.
    val touched =
        Modifier.pointerInput(drag) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                drag.start(state)
            }
        }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    // "Show (N)" and "Back" slide the sheet away first; nothing else is taken while it goes.
    val act: (CategoryAction) -> Unit = { action ->
        val closes = action == CategoryAction.ShowResults || action == CategoryAction.CloseFilter
        if (!closing && closes) {
            closing = true
            scope.launch {
                try {
                    state.hide()
                } finally {
                    // Also when a touch interrupts the animation: the choice was made.
                    currentOnAction(action)
                }
            }
        } else if (!closing) {
            currentOnAction(action)
        }
    }
    ModalBottomSheet(
        dragHandle = { Box(touched) { BottomSheetDefaults.DragHandle() } },
        onDismissRequest = { currentOnAction(CategoryAction.CloseFilter) },
        sheetState = state,
        shape = MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
        containerColor = AppTheme.extraColors.surfaceElevated,
        scrimColor = MaterialTheme.colorScheme.scrim,
    ) {
        BackHandler(enabled = sheet.type != null) { onAction(CategoryAction.DiscardType) }
        FilterSheetContent(sheet, act, touched)
    }
}

/** Both pages of the sheet: the title and the buttons stay, the rows between them scroll. */
@Composable
internal fun FilterSheetContent(
    sheet: FilterSheetUi,
    onAction: (CategoryAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleFocus = remember { FocusRequester() }
    val rowFocus = remember { FocusRequester() }
    var lastType by remember { mutableStateOf<String?>(null) }
    sheet.type?.let { page -> SideEffect { lastType = page.id } }
    val returning = sheet.type == null && lastType != null
    ScreenReaderFocus(titleFocus, key = sheet.type?.id, enabled = !returning)
    ScreenReaderFocus(rowFocus, key = sheet.type?.id, enabled = returning)

    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.lg).padding(bottom = Spacing.lg)) {
        val page = sheet.type
        if (page == null) {
            SheetHeader(stringResource(R.string.catalog_filter), titleFocus) {
                ClearAllButton(sheet.canClear) { onAction(CategoryAction.ClearDraft) }
            }
            Rows {
                items(sheet.types, key = { it.id }) { type ->
                    val focus = if (type.id == lastType) Modifier.screenReaderTarget(rowFocus) else Modifier
                    TypeRow(type, focus) { onAction(CategoryAction.OpenType(type.id)) }
                }
            }
            SheetButtons(
                secondary = stringResource(R.string.catalog_back),
                onSecondary = { onAction(CategoryAction.CloseFilter) },
                primary = stringResource(R.string.catalog_show, sheet.results),
                onPrimary = { onAction(CategoryAction.ShowResults) },
            )
        } else {
            SheetHeader(page.name, titleFocus)
            Rows {
                item(key = "all") {
                    CheckRow(
                        name = stringResource(R.string.catalog_select_all),
                        checked = page.allSelected,
                        onToggle = { onAction(CategoryAction.ToggleAll) },
                    )
                }
                items(page.tags, key = { it.id }) { tag ->
                    CheckRow(
                        name = tag.name,
                        checked = tag.selected,
                        locked = tag.locked,
                        iconUrl = tag.iconUrl,
                        tintIcon = page.tintIcons,
                        onToggle = { onAction(CategoryAction.ToggleTag(tag.id)) },
                    )
                }
            }
            SheetButtons(
                secondary = stringResource(R.string.catalog_back),
                onSecondary = { onAction(CategoryAction.DiscardType) },
                primary = stringResource(R.string.catalog_save),
                onPrimary = { onAction(CategoryAction.SaveType) },
            )
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    focus: FocusRequester,
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .focusable()
                    .semantics { heading() },
        )
        action()
    }
}

@Composable
private fun ClearAllButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = MinTouchTarget),
        colors =
            ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
                disabledContentColor = AppTheme.extraColors.textTertiary,
            ),
    ) {
        Text(stringResource(R.string.catalog_clear_all), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ColumnScope.Rows(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        content = content,
    )
}

private fun Modifier.sheetRow(color: Color): Modifier =
    fillMaxWidth()
        .heightIn(min = MinTouchTarget)
        .background(color)

@Composable
private fun TypeRow(
    type: FilterTypeUi,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val description =
        if (type.selected == 0) {
            stringResource(R.string.catalog_a11y_type_any, type.name)
        } else {
            pluralStringResource(R.plurals.catalog_a11y_type_selected, type.selected, type.name, type.selected)
        }
    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .sheetRow(AppTheme.extraColors.glass)
            .semantics { contentDescription = description },
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                    .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            NameAndValue(
                name = {
                    Text(
                        text = type.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                value = {
                    Text(
                        text =
                            if (type.selected == 0) {
                                stringResource(R.string.catalog_filter_any)
                            } else {
                                stringResource(R.string.catalog_count, type.selected)
                            },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                modifier = Modifier.weight(1f),
            )
            Icon(
                painterResource(R.drawable.ic_catalog_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(TagIcon),
            )
        }
    }
}

/** "Select all" and a tag. A locked tag (of an unavailable room) shows a lock and takes no tap. */
@Composable
private fun CheckRow(
    name: String,
    checked: Boolean,
    onToggle: () -> Unit,
    locked: Boolean = false,
    iconUrl: String? = null,
    tintIcon: Boolean = false,
) {
    val description = if (locked) stringResource(R.string.catalog_a11y_coming_soon, name) else name
    val color = if (locked) AppTheme.extraColors.textTertiary else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = checked, enabled = !locked, role = Role.Checkbox, onValueChange = { onToggle() })
            .sheetRow(AppTheme.extraColors.glass)
            .semantics { contentDescription = description },
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                    .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (iconUrl != null) TagPicture(iconUrl, tintIcon, color)
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = color,
                modifier = Modifier.weight(1f),
            )
            if (locked) {
                Icon(
                    painterResource(R.drawable.ic_catalog_lock),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(CheckBoxSize),
                )
            } else {
                CheckMark(checked)
            }
        }
    }
}

/** Room icons are white: they take the text colour. Material and colour icons stay, inside a thin circle. */
@Composable
private fun TagPicture(
    url: String,
    tint: Boolean,
    color: Color,
) {
    if (tint) {
        CatalogIcon(url, TagIcon, colorFilter = ColorFilter.tint(color))
    } else {
        CatalogIcon(
            url,
            TagIcon,
            modifier = Modifier.clip(CircleShape).border(1.dp, AppTheme.extraColors.separatorTranslucent, CircleShape),
        )
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val shape =
        if (checked) {
            Modifier.background(MaterialTheme.colorScheme.primary, CheckShape)
        } else {
            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CheckShape)
        }
    Box(Modifier.size(CheckBoxSize).then(shape), contentAlignment = Alignment.Center) {
        if (checked) {
            Icon(
                painterResource(R.drawable.ic_catalog_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(CheckIcon),
            )
        }
    }
}

/** Two equal buttons; with a large font one under the other, the primary one on top. */
@Composable
private fun SheetButtons(
    secondary: String,
    onSecondary: () -> Unit,
    primary: String,
    onPrimary: () -> Unit,
) {
    val secondaryColors =
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    val top = Modifier.padding(top = Spacing.lg)
    if (isLargeFont(LocalDensity.current.fontScale)) {
        Column(top, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SheetButton(primary, onPrimary, Modifier.fillMaxWidth())
            SheetButton(secondary, onSecondary, Modifier.fillMaxWidth(), secondaryColors)
        }
    } else {
        Row(top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SheetButton(secondary, onSecondary, Modifier.weight(1f), secondaryColors)
            SheetButton(primary, onPrimary, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SheetButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = MinTouchTarget),
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        colors = colors,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}
