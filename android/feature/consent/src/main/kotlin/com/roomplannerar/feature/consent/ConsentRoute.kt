package com.roomplannerar.feature.consent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ui.MinimiseOnBack

/** The consent request (`add-analytics`, "Consent before data collection"). [onDone] goes on with the launch. */
@Composable
fun ConsentRoute(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConsentViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.done) { if (state.done) done() }
    MinimiseOnBack()
    ConsentScreen(state, viewModel::onAction, modifier)
}
