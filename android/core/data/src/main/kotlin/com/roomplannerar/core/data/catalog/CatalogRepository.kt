package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What the catalog screen shows (`docs/design/screens/catalog.md`, section 6). */
sealed interface CatalogState {
    data object Loading : CatalogState

    data object Offline : CatalogState

    data object Error : CatalogState

    data object Empty : CatalogState

    data class Content(
        val catalog: Catalog,
        val selectedRoom: CatalogRoom,
    ) : CatalogState
}

/** The room chosen by the user, kept between launches. */
interface RoomSelectionStore {
    fun read(): String?

    fun write(roomId: String)
}

class FileRoomSelectionStore(
    private val file: File,
) : RoomSelectionStore {
    override fun read(): String? =
        try {
            file.takeIf { it.isFile }?.readText()
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            null
        }

    override fun write(roomId: String) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(roomId)
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            // The next launch starts with the first room.
        }
    }
}

/**
 * The catalog over the launch documents: it never requests anything itself. New documents applied in the session
 * arrive as a new state; the selected room is kept by its id.
 */
@Singleton
class CatalogRepository
    @Inject
    constructor(
        private val launchData: LaunchData,
        private val rooms: RoomSelectionStore,
        private val retryPolicy: ManualRetryPolicy,
        origin: ApiOrigin,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val parser = CatalogParser(AssetUrlRule(origin))
        private val selection = MutableStateFlow<String?>(null)

        /** The documents and the catalog built from them travel together, so one never runs ahead of the other. */
        private val parsed: Flow<Pair<LaunchSnapshot?, Catalog?>> =
            launchData.snapshot.map { it to it?.let(::parse) }.flowOn(io)

        val state: Flow<CatalogState> =
            combine(
                parsed,
                launchData.attemptActive,
                selection.onStart { restoreSelection() },
            ) { (snapshot, catalog), attemptActive, selectedId ->
                resolve(snapshot, catalog, attemptActive, selectedId)
            }.distinctUntilChanged()
                .flowOn(io)

        /** A tap on an unavailable or unknown room changes nothing. */
        suspend fun selectRoom(room: CatalogRoom) {
            if (!room.available) return
            selection.value = room.id
            withContext(io) { rooms.write(room.id) }
        }

        /**
         * "Retry": one attempt of the launch loader. Without a connection nothing is requested and the screen gets
         * [ManualRetryDecision.StillOffline] to show the hint. The attempt survives the caller's cancellation.
         */
        suspend fun retry(): ManualRetryDecision {
            val decision = retryPolicy.onManualRetry()
            if (decision == ManualRetryDecision.Proceed) launchData.refresh()
            return decision
        }

        private fun restoreSelection() {
            if (selection.value == null) selection.compareAndSet(null, rooms.read())
        }

        @Suppress("ReturnCount")
        private fun parse(snapshot: LaunchSnapshot): Catalog? {
            val menu = snapshot.body(LaunchPart.Menu) ?: return null
            val models = snapshot.body(LaunchPart.Models) ?: return null
            return parser.parse(menu, models, snapshot.body(LaunchPart.Tags))
        }

        @Suppress("ReturnCount")
        private fun resolve(
            snapshot: LaunchSnapshot?,
            catalog: Catalog?,
            attemptActive: Boolean,
            selectedId: String?,
        ): CatalogState {
            if (catalog != null) {
                val room = catalog.selectedRoom(selectedId)
                return if (room == null || catalog.isEmpty) CatalogState.Empty else CatalogState.Content(catalog, room)
            }
            return when {
                snapshot == null || attemptActive -> CatalogState.Loading
                snapshot.isServerErrorWithoutCatalog || snapshot.catalogAvailable -> CatalogState.Error
                else -> CatalogState.Offline
            }
        }
    }
