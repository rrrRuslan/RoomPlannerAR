package com.roomplannerar.nativeapp.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.feature.catalog.ReplacementRequest
import com.roomplannerar.nativeapp.R

/** A category that no catalog has: the "replacement unavailable" state. */
private const val GONE_CATEGORY = "gone"

/** Stands in for the editor: it opens the catalog and shows what came back. */
@Composable
fun CatalogDebugScreen(
    uiState: CatalogDebugUiState,
    onAdd: () -> Unit,
    onReplace: (ReplacementRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var surface by rememberSaveable { mutableStateOf(Surface.Floor) }
    var holds by rememberSaveable { mutableStateOf(false) }
    var stands by rememberSaveable { mutableStateOf(false) }
    val replace = { id: String -> onReplace(ReplacementRequest(id, surface, holds, stands)) }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            val model = uiState.delivered
            Text(
                text =
                    if (model == null) {
                        stringResource(R.string.debug_catalog_nothing)
                    } else {
                        stringResource(R.string.debug_catalog_delivered, model.name, model.version, model.format)
                    },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = Spacing.lg),
            )
        }
        item { WideButton(stringResource(R.string.debug_catalog_add), onAdd) }
        item { Text(stringResource(R.string.debug_catalog_replace), style = MaterialTheme.typography.titleLarge) }
        items(Surface.entries) { entry ->
            Choice(entry.name, Modifier.selectable(entry == surface, role = Role.RadioButton) { surface = entry }) {
                RadioButton(selected = entry == surface, onClick = null)
            }
        }
        item {
            Choice(
                stringResource(R.string.debug_catalog_holds),
                Modifier.toggleable(holds, role = Role.Checkbox) { holds = it },
            ) { Checkbox(checked = holds, onCheckedChange = null) }
        }
        item {
            Choice(
                stringResource(R.string.debug_catalog_stands),
                Modifier.toggleable(stands, role = Role.Checkbox) { stands = it },
            ) { Checkbox(checked = stands, onCheckedChange = null) }
        }
        items(uiState.categories, key = { it.id }) { category ->
            WideButton(stringResource(R.string.debug_catalog_replace_in, category.name)) { replace(category.id) }
        }
        item { WideButton(stringResource(R.string.debug_catalog_replace_gone)) { replace(GONE_CATEGORY) } }
    }
}

@Composable
private fun WideButton(
    label: String,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)) { Text(label) }
}

@Composable
private fun Choice(
    label: String,
    modifier: Modifier,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        control()
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showBackground = true)
@Composable
private fun NothingDeliveredPreview() {
    RoomPlannerTheme { CatalogDebugScreen(CatalogDebugUiState(), onAdd = {}, onReplace = {}) }
}

@Preview(showBackground = true)
@Composable
private fun DeliveredPreview() {
    RoomPlannerTheme {
        CatalogDebugScreen(
            CatalogDebugUiState(listOf(DebugCategory("1", "Chairs")), Delivered("Oslo chair", 1, "GLB")),
            onAdd = {},
            onReplace = {},
        )
    }
}
