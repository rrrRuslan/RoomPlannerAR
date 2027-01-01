package com.roomplannerar.feature.roomscan

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.text.safeStringResource

/** A length with its name: one field with meters, or feet and inches. */
@Composable
internal fun LengthField(
    @StringRes name: Int,
    input: LengthInput,
    onChange: (LengthInput) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
) {
    val isMetric = input.units == LengthUnits.METRIC
    val nameText = safeStringResource(name)
    val main: @Composable (Modifier) -> Unit = { place ->
        NumberField(
            value = input.main,
            filter = { input.withMain(it).main },
            onChange = { onChange(input.withMain(it)) },
            unit = if (isMetric) R.string.room_scan_unit_m else R.string.room_scan_unit_ft,
            label =
                safeStringResource(
                    if (isMetric) R.string.room_scan_field_meters else R.string.room_scan_field_feet,
                    nameText,
                ),
            keyboard =
                KeyboardOptions(
                    keyboardType = if (isMetric) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = if (isMetric) imeAction else ImeAction.Next,
                ),
            isError = isError,
            modifier = place,
        )
    }
    val inches: @Composable (Modifier) -> Unit = { place ->
        NumberField(
            value = input.inches,
            filter = { input.withInches(it).inches },
            onChange = { onChange(input.withInches(it)) },
            unit = R.string.room_scan_unit_in,
            label = safeStringResource(R.string.room_scan_field_inches, nameText),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            isError = isError,
            modifier = place,
        )
    }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs)) {
        // The fields say it themselves.
        Text(nameText, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium)
        when {
            isMetric -> {
                main(Modifier.fillMaxWidth())
            }

            isLargeLayout() -> {
                main(Modifier.fillMaxWidth())
                inches(Modifier.fillMaxWidth())
            }

            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    main(Modifier.weight(1f))
                    inches(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    filter: (String) -> String,
    onChange: (String) -> Unit,
    @StringRes unit: Int,
    label: String,
    keyboard: KeyboardOptions,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    // The field must see its own text at once, not after the state has come back.
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = filter(it)
            onChange(text)
        },
        modifier = modifier.semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.bodyLarge,
        suffix = { Text(safeStringResource(unit), Modifier.clearAndSetSemantics {}) },
        isError = isError,
        keyboardOptions = keyboard,
        singleLine = true,
        shape = MaterialTheme.shapes.small,
    )
}

/** The reason under a field; the screen reader says it when it appears. */
@Composable
internal fun FieldError(
    text: String?,
    modifier: Modifier = Modifier,
) {
    if (text == null) return
    Text(
        text,
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}
