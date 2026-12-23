package com.roomplannerar.feature.gallery

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.repository.GalleryRepository
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the delete action covers; the dialog words each case differently. */
enum class DeleteScope {
    Selected,

    /** Everything in the tab. */
    All,

    /** Everything the search found; the items it hides stay. */
    Found,
}

/** The open dialog. [ids] are fixed when it opens: exactly what it names is deleted. */
@Immutable
data class DeleteConfirmation(
    val ids: ImmutableSet<String>,
    val scope: DeleteScope,
    val tab: GalleryTab,
)

/** [count] items could not be deleted. Every failure has its own [number], so its message appears again. */
@Immutable
data class DeleteFailure(
    val number: Int,
    val count: Int,
    val tab: GalleryTab,
)

@Immutable
data class DeletionState(
    val confirmation: DeleteConfirmation? = null,
    /** The deletion takes long: a spinner covers the screen. */
    val blocking: Boolean = false,
    val failure: DeleteFailure? = null,
    /** A deletion is over and the counter has not taken the focus yet. */
    val finished: Boolean = false,
)

private const val BLOCK_AFTER_MILLIS = 300L

/** One deletion at a time: confirmation, the work itself and what it could not remove. */
internal class GalleryDeletion(
    private val repository: GalleryRepository,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(DeletionState())
    val state: StateFlow<DeletionState> = mutableState.asStateFlow()

    private var deleting = false
    private var failures = 0

    /** "Delete" takes the selected items, "Delete All" (nothing selected) all that [page] shows. */
    fun request(page: GalleryPage) {
        val content = page.content as? GalleryUiState.Content
        val selected = page.selected
        if (content == null || selected == null || deleting) return
        val ids =
            selected.ifEmpty {
                content.sections
                    .flatMap { it.items }
                    .map { it.id }
                    .toImmutableSet()
            }
        val covers =
            when {
                selected.isNotEmpty() -> DeleteScope.Selected
                content.matched != null -> DeleteScope.Found
                else -> DeleteScope.All
            }
        mutableState.update { it.copy(confirmation = DeleteConfirmation(ids, covers, page.tab)) }
    }

    fun dismiss() {
        mutableState.update { it.copy(confirmation = null) }
    }

    /** False when there was nothing to confirm (a second tap). */
    fun confirm(): Boolean {
        val request = mutableState.value.confirmation ?: return false
        dismiss()
        deleting = true
        scope.launch {
            val slow =
                launch {
                    delay(BLOCK_AFTER_MILLIS)
                    mutableState.update { it.copy(blocking = true) }
                }
            val failed = repository.delete(request.ids)
            slow.cancel()
            deleting = false
            val failure = DeleteFailure(++failures, failed.size, request.tab).takeIf { failed.isNotEmpty() }
            mutableState.update { it.copy(blocking = false, failure = failure, finished = true) }
        }
        return true
    }

    fun counterFocused() {
        mutableState.update { it.copy(finished = false) }
    }

    fun failureShown() {
        mutableState.update { it.copy(failure = null) }
    }
}
