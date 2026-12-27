package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.launch.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** A model whose file is on the device, ready to be placed. */
data class ReadyModel(
    val model: CatalogModel,
    /** The version of [file]; older than the catalog one when the update could not be downloaded. */
    val version: Long,
    val file: File,
)

/** Where a chosen model goes: the editor (slice 7a). */
fun interface ModelInsertionTarget {
    fun insert(model: ReadyModel)
}

/** The state of a model card (`docs/design/screens/catalog.md`, section 4). */
sealed interface ModelCardState {
    data object NotDownloaded : ModelCardState

    /** [percent] is null while the received file is verified. */
    data class Downloading(
        val percent: Int?,
    ) : ModelCardState

    data class Failed(
        val failure: DownloadFailure,
    ) : ModelCardState

    data object Downloaded : ModelCardState
}

/** What a selection did at once. */
enum class SelectResult {
    /** The model is ready: [ModelDownloads.ModelList.insertWhenReady] gets it now. */
    Ready,

    /** The model is downloading and is inserted when it is ready. */
    Downloading,

    /** No file and no connection: show the message, nothing changed. */
    Offline,

    /** The list is closed or its model is already inserted. */
    Ignored,
}

/** A message that is not visible on the card alone. */
enum class ListEvent { NoSpace, }

/** Diagnostic events: the type and code of a failure only, never URLs, paths or exceptions. */
fun interface CatalogDiagnostics {
    fun log(event: String)
}

/**
 * The model downloads of the whole process. At most one runs per category; it belongs to the process, so it finishes
 * after the screen is gone. A screen uses it through its own [ModelList].
 *
 * One selection in the whole process waits to be inserted: a new one replaces it. All transitions happen under one
 * lock, which is never held for disk work of the main thread.
 */
@Singleton
class ModelDownloads
    @Inject
    constructor(
        private val transfer: ModelTransfer,
        private val store: ModelFileStore,
        private val connectivity: ConnectivityMonitor,
        private val diagnostics: CatalogDiagnostics,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val lock = Any()

        /** Selections are applied in the order of the taps (the mutex is fair). */
        private val order = Mutex()
        private val running = HashMap<String, Download>() // by category id

        /** Jobs that may still hold a temporary file, by category id. */
        private val unfinished = HashMap<String, MutableList<Job>>()
        private val lists = HashSet<ModelList>()
        private val activity = MutableStateFlow(Activity())

        /** The selection that waits for its download. */
        private var waiting: Waiting? = null

        /** The model that its list has to insert. */
        private val handoff = MutableStateFlow<Handoff?>(null)

        /** One per opened category screen; call [ModelList.close] when the category is left. */
        fun openList(categoryId: String): ModelList = ModelList(categoryId).also { synchronized(lock) { lists += it } }

        private data class Activity(
            /** Progress by model id. */
            val downloading: Map<String, Int?> = emptyMap(),
            /** Error states by category id, then model id. */
            val failed: Map<String, Map<String, DownloadFailure>> = emptyMap(),
            /** Changed by every selection, so that the files are looked at again. */
            val revision: Int = 0,
        ) {
            fun without(model: CatalogModel) =
                copy(failed = failed + (model.categoryId to failed[model.categoryId].orEmpty() - model.id))
        }

        private class Waiting(
            val list: ModelList,
            val modelId: String,
        )

        private class Handoff(
            val list: ModelList,
            val ready: ReadyModel,
        )

        private class Download(
            val model: CatalogModel,
        ) {
            var cancelled = false // guarded by `lock`
            lateinit var job: Job
        }

        inner class ModelList internal constructor(
            internal val categoryId: String,
        ) {
            private var closed = false // guarded by `lock`, like `inserted`
            private var inserted = false
            internal val messages = Channel<ListEvent>(Channel.BUFFERED)

            val events: Flow<ListEvent> = messages.receiveAsFlow()

            /** The card states of [models]; a file removed from the device reads as not downloaded. */
            fun cards(models: List<CatalogModel>): Flow<Map<String, ModelCardState>> =
                activity
                    .map { now ->
                        val stored = store.all()
                        val failed = now.failed[categoryId].orEmpty()
                        models.associate { model ->
                            val id = model.id
                            id to
                                when {
                                    id in now.downloading -> ModelCardState.Downloading(now.downloading[id])
                                    id in failed -> ModelCardState.Failed(failed.getValue(id))
                                    id in stored -> ModelCardState.Downloaded
                                    else -> ModelCardState.NotDownloaded
                                }
                        }
                    }.distinctUntilChanged()
                    .flowOn(io)

            /**
             * A tap on a model. The last selection wins; the download of another category goes on. Call it on the
             * main thread: selections apply in the order of the calls.
             */
            suspend fun select(model: CatalogModel): SelectResult {
                require(model.categoryId == categoryId)
                return order.withLock {
                    withContext(io) { store.find(model.id) } // the file may have been removed
                    synchronized(lock) { apply(model) }
                }
            }

            /** Under `lock`. */
            @Suppress("ReturnCount")
            private fun apply(model: CatalogModel): SelectResult {
                if (closed || inserted) return SelectResult.Ignored
                activity.update { it.copy(revision = it.revision + 1) }
                val current = running[categoryId]
                if (current?.model?.id == model.id && current.model.file == model.file) {
                    waitFor(model)
                    return SelectResult.Downloading
                }
                val online = connectivity.isOnline.value
                val stored = store.cached(model.id)
                return when {
                    stored != null && (stored.version >= model.version || !online) -> {
                        cancel(current)
                        waitFor(model)
                        handToWaiting(model, stored)
                        SelectResult.Ready
                    }

                    !online -> {
                        SelectResult.Offline
                    }

                    else -> {
                        cancel(current)
                        waitFor(model)
                        start(model)
                        SelectResult.Downloading
                    }
                }
            }

            /** Under `lock`: this selection replaces whatever waited or was not inserted yet. */
            private fun waitFor(model: CatalogModel) {
                waiting = Waiting(this, model.id)
                handoff.value = null
            }

            /**
             * Suspends until the selected model is ready, gives it to [target] and returns: close the catalog then.
             * Collect it on the main thread: nothing can happen between the check that the screen is still open and
             * the insertion.
             */
            suspend fun insertWhenReady(target: ModelInsertionTarget) {
                target.insert(handoff.mapNotNull { take() }.first())
            }

            private fun take(): ReadyModel? =
                synchronized(lock) {
                    val mine = handoff.value?.takeIf { it.list === this && !closed } ?: return null
                    handoff.value = null
                    inserted = true
                    mine.ready
                }

            /**
             * The category is left: nothing is inserted any more, error states are forgotten, downloads go on. Call it
             * in the "Back" handler, not only in `onCleared`: the screen leaves before its ViewModel is cleared.
             */
            fun close() {
                synchronized(lock) {
                    closed = true
                    lists -= this
                    if (waiting?.list === this) waiting = null
                    if (handoff.value?.list === this) handoff.value = null
                    if (lists.none { it.categoryId == categoryId }) {
                        activity.update { it.copy(failed = it.failed - categoryId) }
                    }
                }
            }
        }

        /** Under `lock`. */
        private fun handToWaiting(
            model: CatalogModel,
            stored: StoredModel,
        ) {
            val mine = waiting?.takeIf { it.modelId == model.id } ?: return
            waiting = null
            activity.update { it.without(model) }
            handoff.value = Handoff(mine.list, ReadyModel(model, stored.version, stored.file))
        }

        /** Under `lock`. */
        private fun cancel(download: Download?) {
            if (download == null) return
            download.cancelled = true
            download.job.cancel()
            finish(download)
        }

        /** Under `lock`. */
        private fun finish(download: Download) {
            running.remove(download.model.categoryId, download)
            activity.update { it.copy(downloading = it.downloading - download.model.id) }
        }

        /** Under `lock`. */
        private fun start(model: CatalogModel) {
            val download = Download(model)
            running[model.categoryId] = download
            activity.update { it.without(model).copy(downloading = it.downloading + (model.id to 0)) }
            val jobs = unfinished.getOrPut(model.categoryId) { mutableListOf() }
            jobs.removeAll { it.isCompleted }
            val earlier = jobs.toList()
            download.job =
                scope.launch(io, start = CoroutineStart.LAZY) {
                    // A cancelled download still holds its temporary file: the free space is checked without it.
                    // Also waited for when this one is cancelled, so that the next one can rely on it.
                    withContext(NonCancellable) { earlier.joinAll() }
                    ensureActive()
                    run(download)
                }
            jobs += download.job
            download.job.start()
        }

        private suspend fun run(download: Download) {
            val result =
                try {
                    transferWhileOnline(download)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,
                ) {
                    TransferResult.Failed(DownloadFailure.Storage)
                }
            if (result !is TransferResult.Failed) return
            // The socket error often arrives before the network event: wait briefly to name the reason.
            val lost =
                result.broken &&
                    withTimeoutOrNull(STATE_WAIT_MILLIS) { connectivity.isOnline.first { !it } } != null
            fail(download, if (lost) TransferResult.Failed(DownloadFailure.Offline) else result)
        }

        /** A lost connection ends the transfer at once instead of waiting for the read timeout. */
        private suspend fun transferWhileOnline(download: Download): TransferResult =
            coroutineScope {
                val verifying = AtomicBoolean()
                val work =
                    async {
                        transfer.run(
                            spec = download.model.file,
                            onProgress = { progress(download, it) },
                            onVerifying = {
                                verifying.set(true)
                                progress(download, null)
                            },
                            publish = { publish(download, it) },
                        )
                    }
                val watcher =
                    launch {
                        connectivity.isOnline.first { !it }
                        if (!verifying.get()) work.cancel()
                    }
                try {
                    work.await()
                } catch (
                    @Suppress("SwallowedException") lost: CancellationException,
                ) {
                    ensureActive() // cancelled by a new selection, not by the lost connection
                    TransferResult.Failed(DownloadFailure.Offline)
                } finally {
                    watcher.cancel()
                }
            }

        private fun progress(
            download: Download,
            percent: Int?,
        ) {
            synchronized(lock) {
                if (download.cancelled) return
                activity.update { it.copy(downloading = it.downloading + (download.model.id to percent)) }
            }
        }

        private fun publish(
            download: Download,
            temporary: File,
        ) {
            val model = download.model
            val replaced =
                synchronized(lock) {
                    if (download.cancelled) return
                    val (stored, replaced) = store.commit(temporary, model.id, model.version)
                    finish(download)
                    handToWaiting(model, stored)
                    replaced
                }
            replaced?.delete()
        }

        @Suppress("ReturnCount")
        private fun fail(
            download: Download,
            result: TransferResult.Failed,
        ) {
            val model = download.model
            store.find(model.id) // outside the lock: is the stored version still there?
            synchronized(lock) {
                if (download.cancelled) return
                finish(download)
                val stored = store.cached(model.id)
                if (stored != null) {
                    // "Model version updates": the stored version is inserted, no error and no report.
                    handToWaiting(model, stored)
                    return
                }
                if (waiting?.modelId == model.id) waiting = null
                diagnostics.log(
                    "model_download_failed error_code=${result.failure.errorCode} status=${result.status ?: "-"}",
                )
                val open = lists.filter { it.categoryId == model.categoryId }
                if (open.isEmpty()) return
                activity.update {
                    val failed = it.failed[model.categoryId].orEmpty() + (model.id to result.failure)
                    it.copy(failed = it.failed + (model.categoryId to failed))
                }
                if (result.failure == DownloadFailure.NoSpace) {
                    open.forEach { it.messages.trySend(ListEvent.NoSpace) }
                }
            }
        }

        private companion object {
            const val STATE_WAIT_MILLIS = 1_000L
        }
    }
