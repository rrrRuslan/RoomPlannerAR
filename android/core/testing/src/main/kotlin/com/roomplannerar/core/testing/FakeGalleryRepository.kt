package com.roomplannerar.core.testing

import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/**
 * Controllable gallery storage: push items with [emit]; simulate a read failure with [failNext]
 * (fails the next subscription) or [emitError] (fails the running subscription).
 * Ids in [failToDelete] stay after [delete].
 */
class FakeGalleryRepository : GalleryRepository {
    private val events = MutableSharedFlow<Result<List<GalleryItem>>>(replay = 1)
    private var failures = 0
    var failToDelete: Set<String> = emptySet()

    suspend fun emit(value: List<GalleryItem>) = events.emit(Result.success(value))

    suspend fun emitError() = events.emit(Result.failure(IllegalStateException("Storage unavailable")))

    fun failNext(times: Int = 1) {
        failures = times
    }

    override fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>> =
        flow {
            if (failures > 0) {
                failures--
                error("Storage unavailable")
            }
            events.collect { result -> emit(result.getOrThrow().filter { it.kind == kind }) }
        }

    override suspend fun delete(ids: Set<String>): Set<String> {
        val removed = ids - failToDelete
        events.replayCache
            .lastOrNull()
            ?.getOrNull()
            ?.let { items -> emit(items.filterNot { it.id in removed }) }
        return ids intersect failToDelete
    }
}
