package com.roomplannerar.nativeapp.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.catalog.CatalogRepository
import com.roomplannerar.core.data.catalog.CatalogState
import com.roomplannerar.core.data.catalog.ReadyModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** What the insertion interface received. */
data class Delivered(
    val name: String,
    val version: Long,
    /** By the header of the file. */
    val format: String,
)

data class DebugCategory(
    val id: String,
    val name: String,
)

data class CatalogDebugUiState(
    /** Categories that can be opened now. */
    val categories: List<DebugCategory> = emptyList(),
    val delivered: Delivered? = null,
)

internal fun formatOf(file: File): String =
    try {
        val head = ByteArray(GLB_MAGIC.length)
        val read = file.inputStream().use { it.read(head) }
        if (read == head.size && String(head, Charsets.US_ASCII) == GLB_MAGIC) "GLB" else "unknown"
    } catch (
        @Suppress("SwallowedException") failure: IOException,
    ) {
        "unreadable"
    }

private const val GLB_MAGIC = "glTF"

@HiltViewModel
class CatalogDebugViewModel
    @Inject
    constructor(
        repository: CatalogRepository,
    ) : ViewModel() {
        private val delivered = MutableStateFlow<Delivered?>(null)

        val uiState: StateFlow<CatalogDebugUiState> =
            combine(repository.state, delivered) { state, model ->
                val categories =
                    (state as? CatalogState.Content)
                        ?.catalog
                        ?.let { catalog ->
                            catalog.rooms
                                .flatMap { it.categories }
                                .distinctBy { it.id }
                                .filter { catalog.openableCategory(it.id) != null }
                        }.orEmpty()
                CatalogDebugUiState(categories.map { DebugCategory(it.id, it.name) }, model)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CatalogDebugUiState())

        fun deliver(model: ReadyModel) {
            delivered.value = Delivered(model.model.name, model.version, formatOf(model.file))
        }
    }
