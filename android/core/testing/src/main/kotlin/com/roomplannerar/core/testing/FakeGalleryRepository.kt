package com.roomplannerar.core.testing

import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.repository.GalleryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Controllable gallery storage: push items with [emit], simulate a read failure with [failNext]. */
class FakeGalleryRepository : GalleryRepository {
    private val items = MutableSharedFlow<List<GalleryItem>>(replay = 1)
    private var failures = 0

    suspend fun emit(value: List<GalleryItem>) = items.emit(value)

    fun failNext(times: Int = 1) {
        failures = times
    }

    override fun observeItems(): Flow<List<GalleryItem>> =
        flow {
            if (failures > 0) {
                failures--
                error("Storage unavailable")
            }
            emitAll(items)
        }
}
