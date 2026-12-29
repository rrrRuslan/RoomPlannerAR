package com.roomplannerar.feature.consent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** "Privacy" of the guide menu (`add-analytics`, "Consent can be changed later"). It needs no network. */
@Composable
fun PrivacyRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PrivacyScreen(
        uiState = state,
        onAction = { if (it == PrivacyAction.Back) onBack() else viewModel.onAction(it) },
        modifier = modifier,
    )
}
