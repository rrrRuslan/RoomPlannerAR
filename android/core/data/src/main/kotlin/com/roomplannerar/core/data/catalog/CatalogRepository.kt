package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicReference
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

/** Keep [file] in `noBackupFilesDir`, like the rest of the catalog data. The write is atomic. */
class FileRoomSelectionStore(
    private val file: File,
) : RoomSelectionStore {
    override fun read(): String? =
        try {
            file.takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            null
        }

    override fun write(roomId: String) {
        val temporary = File(file.path + ".tmp")
        try {
            file.parentFile?.mkdirs()
            FileOutputStream(temporary).use {
                it.write(roomId.toByteArray())
                it.fd.sync()
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            temporary.delete() // the previous choice stays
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
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val parser = CatalogParser(AssetUrlRule(origin))

        /** The room to show: the remembered one until a room is shown, then that one for the whole process. */
        private val selection = MutableStateFlow<String?>(null)
        private val chosen = AtomicReference<String>()
        private val writes = Mutex()

        /**
         * The documents and the catalog built from them travel together, so one never runs ahead of the other. Parsed
         * once per snapshot, whatever the number of screens.
         */
        private val parsed: SharedFlow<Pair<LaunchSnapshot?, Catalog?>> =
            launchData.snapshot
                .map { it to it?.let(::parse) }
                .flowOn(io)
                .shareIn(scope, SharingStarted.Lazily, replay = 1)

        /** A new screen gets the latest state at once. */
        val state: SharedFlow<CatalogState> =
            combine(
                parsed,
                launchData.attemptActive,
                selection.onStart { restoreSelection() },
            ) { (snapshot, catalog), attemptActive, selectedId ->
                resolve(snapshot, catalog, attemptActive, selectedId)
            }.distinctUntilChanged()
                .flowOn(io)
                .shareIn(scope, SharingStarted.Lazily, replay = 1)

        /** Every picture of the catalog, only when it is built from fresh documents. */
        val picturesInUse: Flow<Set<String>> =
            parsed.mapNotNull { (snapshot, catalog) ->
                val fresh = PICTURE_PARTS.all { snapshot?.isFresh(it) == true }
                catalog?.takeIf { fresh }?.pictureUrls()
            }

        /**
         * A tap on an unavailable or unknown room changes nothing. Saved outside the scope of the screen, one write
         * after another, so the last choice wins.
         */
        fun selectRoom(room: CatalogRoom) {
            if (!room.available) return
            chosen.set(room.id)
            selection.value = room.id
            scope.launch(io) { writes.withLock { rooms.write(chosen.get()) } }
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
                // A replacement of the remembered room stays for the session; it is not written to the disk.
                if (room != null && !catalog.isEmpty) selection.compareAndSet(selectedId, room.id)
                return if (room == null || catalog.isEmpty) CatalogState.Empty else CatalogState.Content(catalog, room)
            }
            return when {
                snapshot == null || attemptActive -> CatalogState.Loading
                snapshot.isServerErrorWithoutCatalog || snapshot.catalogAvailable -> CatalogState.Error
                else -> CatalogState.Offline
            }
        }

        private companion object {
            val PICTURE_PARTS = listOf(LaunchPart.Menu, LaunchPart.Models, LaunchPart.Tags)
        }
    }
