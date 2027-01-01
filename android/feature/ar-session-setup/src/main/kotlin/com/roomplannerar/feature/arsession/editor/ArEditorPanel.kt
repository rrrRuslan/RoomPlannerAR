package com.roomplannerar.feature.arsession.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.onetime.SettledTouches
import com.roomplannerar.feature.arsession.LARGE_FONT
import com.roomplannerar.feature.arsession.R
import com.roomplannerar.feature.arsession.cameraOverlay

private const val CROSSFADE_MILLIS = 150
internal const val SLOTS = 5
private val CircleSize = 56.dp
private val IconSize = 24.dp
private val PanelHeight = 68.dp
internal val PanelInsetHorizontal = 8.dp
private val PanelInsetVertical = 6.dp

/** A screen of 360dp without the margins of the panel; a narrower one has two rows. */
private val NarrowPanel = 328.dp

/**
 * The panel of the three states, in one row; in two when the font is large, the screen narrow or a word does not fit.
 * "Save", photo, video and replace keep their places and do nothing until their slices.
 */
@OptIn(ExperimentalAnimationApi::class) // `Transition.Crossfade`: it tells when the fade is over.
@Composable
fun ArEditorPanel(
    panel: EditorPanel,
    addEnabled: Boolean,
    onAction: (ArEditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = updateTransition(panel, label = "panel")
    val reduceMotion = rememberReduceMotion()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val twoRows = needsTwoRows(maxWidth)
        transition.Crossfade(
            animationSpec = if (reduceMotion) snap() else tween(CROSSFADE_MILLIS),
            contentKey = { it::class },
        ) { shown ->
            // A double tap on "Place item" must not press "Add item", which comes to the same place.
            SettledTouches(moving = transition.currentState::class != transition.targetState::class) {
                val slots = slotsOf(shown, addEnabled, onAction)
                if (twoRows) TwoRows(slots) else OneRow(slots)
            }
        }
    }
}

@Composable
internal fun needsTwoRows(width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val words = listOf(stringResource(R.string.ar_editor_cancel), stringResource(R.string.ar_editor_save))
    return with(LocalDensity.current) {
        val slot = (width - PanelInsetHorizontal * 2) / SLOTS
        fontScale > LARGE_FONT ||
            width < NarrowPanel ||
            words.any {
                measurer
                    .measure(it, style, maxLines = 1)
                    .size.width
                    .toDp() > slot
            }
    }
}

/** A button of the panel: a word ([icon] is null) or a circle with an icon. */
private data class Slot(
    @StringRes val label: Int,
    @DrawableRes val icon: Int? = null,
    /** The yellow button in the middle. */
    val main: Boolean = false,
    val enabled: Boolean = true,
    /** Null: the button does nothing. An unavailable button with an action still takes the tap. */
    val onClick: (() -> Unit)? = null,
)

/** The five slots from left to right. */
private fun slotsOf(
    panel: EditorPanel,
    addEnabled: Boolean,
    onAction: (ArEditorAction) -> Unit,
): List<Slot> {
    fun send(action: ArEditorAction): () -> Unit = { onAction(action) }

    val idle = panel == EditorPanel.Idle
    val cancel = Slot(R.string.ar_editor_cancel, enabled = idle, onClick = send(ArEditorAction.Cancel).takeIf { idle })
    val save = Slot(R.string.ar_editor_save, enabled = false)
    val replace = Slot(R.string.ar_editor_replace, R.drawable.ar_editor_replace, enabled = false)
    val middle =
        when (panel) {
            EditorPanel.Idle -> {
                val add = send(ArEditorAction.AddItem).takeIf { addEnabled }
                listOf(
                    Slot(R.string.ar_editor_take_photo, R.drawable.ar_editor_photo, enabled = false),
                    Slot(R.string.ar_editor_add, R.drawable.ar_editor_add, true, addEnabled, add),
                    Slot(R.string.ar_editor_record_video, R.drawable.ar_editor_video, enabled = false),
                )
            }

            is EditorPanel.Pending -> {
                val remove = send(ArEditorAction.Remove)
                val place = send(ArEditorAction.Confirm)
                listOf(
                    Slot(R.string.ar_editor_remove, R.drawable.ar_editor_delete, onClick = remove),
                    Slot(R.string.ar_editor_place, R.drawable.ar_editor_check, true, panel.confirmReady, place),
                    replace,
                )
            }

            EditorPanel.Selected -> {
                val delete = send(ArEditorAction.Delete)
                val done = send(ArEditorAction.Done)
                listOf(
                    Slot(R.string.ar_editor_delete, R.drawable.ar_editor_delete, onClick = delete),
                    Slot(R.string.ar_editor_done, R.drawable.ar_editor_check, main = true, onClick = done),
                    replace,
                )
            }
        }
    return listOf(cancel) + middle + save
}

@Composable
private fun OneRow(slots: List<Slot>) {
    PanelPill {
        slots.forEach { slot ->
            Box(Modifier.weight(1f), Alignment.Center) { PanelButton(slot) }
        }
    }
}

@Composable
private fun TwoRows(slots: List<Slot>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        PanelPill {
            slots.subList(1, SLOTS - 1).forEach { slot ->
                Box(Modifier.weight(1f), Alignment.Center) { PanelButton(slot) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(slots.first(), slots.last()).forEach { slot ->
                WordButton(slot, cameraOverlay, Modifier.weight(1f).heightIn(min = MinTouchTarget))
            }
        }
    }
}

@Composable
private fun PanelPill(content: @Composable RowScope.() -> Unit) {
    Surface(shape = CircleShape, color = cameraOverlay, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .heightIn(min = PanelHeight)
                .padding(horizontal = PanelInsetHorizontal, vertical = PanelInsetVertical),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun PanelButton(slot: Slot) {
    if (slot.icon == null) {
        WordButton(slot, Color.Transparent, Modifier.defaultMinSize(CircleSize, CircleSize))
    } else {
        CircleButton(slot, slot.icon)
    }
}

/** "Unavailable" for the screen reader, also when the tap is still taken. */
private fun Modifier.slotSemantics(slot: Slot) =
    semantics {
        role = Role.Button
        if (!slot.enabled) disabled()
    }

@Composable
private fun WordButton(
    slot: Slot,
    color: Color,
    modifier: Modifier,
) {
    Surface(
        onClick = { slot.onClick?.invoke() },
        enabled = slot.onClick != null,
        shape = CircleShape,
        color = color,
        contentColor =
            when {
                !slot.enabled -> AppTheme.extraColors.textTertiary
                slot.label == R.string.ar_editor_save -> AppTheme.extraColors.textAction
                else -> MaterialTheme.colorScheme.onSurface
            },
        modifier = modifier.slotSemantics(slot),
    ) {
        Box(Modifier.padding(vertical = Spacing.sm), Alignment.Center) {
            Text(stringResource(slot.label), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CircleButton(
    slot: Slot,
    @DrawableRes icon: Int,
) {
    Surface(
        onClick = { slot.onClick?.invoke() },
        enabled = slot.onClick != null,
        shape = CircleShape,
        color =
            when {
                !slot.enabled -> Color.Transparent
                slot.main -> MaterialTheme.colorScheme.primary
                else -> AppTheme.extraColors.glass
            },
        contentColor =
            when {
                !slot.enabled -> AppTheme.extraColors.textTertiary
                slot.main -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            },
        modifier = Modifier.size(CircleSize).slotSemantics(slot),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), stringResource(slot.label), Modifier.size(IconSize))
        }
    }
}
