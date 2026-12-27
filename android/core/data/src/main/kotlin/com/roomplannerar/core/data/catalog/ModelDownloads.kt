package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.launch.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

/** Where a chosen model goes: the editor (slice 7a). May be called on any thread. */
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
    /** The model was handed to the insertion target; the catalog closes. */
    Delivered,

    /** The model is downloading and is delivered when it is ready. */
    Downloading,

    /** No file and no connection: show the message, nothing changed. */
    Offline,

    /** The list is closed or has already delivered a model. */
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
 * after the screen is gone. A screen uses it through its own [ModelList], which decides whether the finished model is
 * inserted. All transitions happen under one lock, so a new selection and the end of the previous download cannot
 * both win.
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
        private val running = HashMap<String, Download>() // by category id
        private val lists = HashSet<ModelList>()
        private val activity = MutableStateFlow(Activity())

        /** One per opened category screen; call [ModelList.close] when the category is left. */
        fun openList(
            categoryId: String,
            target: ModelInsertionTarget,
        ): ModelList = ModelList(categoryId, target).also { synchronized(lock) { lists += it } }

        private data class Activity(
            /** Progress by model id. */
            val downloading: Map<String, Int?> = emptyMap(),
            /** Error states by model id. */
            val failed: Map<String, Failure> = emptyMap(),
            /** Changed by every selection, so that the files are looked at again. */
            val revision: Int = 0,
        )

        private data class Failure(
            val categoryId: String,
            val failure: DownloadFailure,
        )

        private class Download(
            val model: CatalogModel,
        ) {
            var cancelled = false // guarded by `lock`
            lateinit var job: Job
        }

        inner class ModelList internal constructor(
            private val categoryId: String,
            private val target: ModelInsertionTarget,
        ) {
            private var selected: String? = null // guarded by `lock`, like the two flags
            private var closed = false
            private var delivered = false
            private val messages = Channel<ListEvent>(Channel.BUFFERED)

            val events: Flow<ListEvent> = messages.receiveAsFlow()

            /** The card states of [models]; a file removed from the device reads as not downloaded. */
            fun cards(models: List<CatalogModel>): Flow<Map<String, ModelCardState>> =
                activity
                    .map { now ->
                        val stored = store.all()
                        models.associate { model ->
                            val id = model.id
                            id to
                                when {
                                    id in now.downloading -> ModelCardState.Downloading(now.downloading[id])
                                    id in now.failed -> ModelCardState.Failed(now.failed.getValue(id).failure)
                                    id in stored -> ModelCardState.Downloaded
                                    else -> ModelCardState.NotDownloaded
                                }
                        }
                    }.distinctUntilChanged()
                    .flowOn(io)

            /** A tap on a model. The last selection wins; the download of another category goes on. */
            fun select(model: CatalogModel): SelectResult {
                require(model.categoryId == categoryId)
                var ready: ReadyModel? = null
                val result =
                    synchronized(lock) {
                        if (closed || delivered) return SelectResult.Ignored
                        activity.update { it.copy(revision = it.revision + 1) }
                        val current = running[categoryId]
                        if (current?.model?.id == model.id && current.model.file == model.file) {
                            selected = model.id
                            return@synchronized SelectResult.Downloading
                        }
                        val stored = store.find(model.id)
                        val usable = stored != null && (stored.version >= model.version || !online())
                        when {
                            usable -> {
                                cancel(current)
                                ready = deliver(model, stored)
                                SelectResult.Delivered
                            }

                            !online() -> {
                                SelectResult.Offline
                            }

                            else -> {
                                cancel(current)
                                selected = model.id
                                start(model)
                                SelectResult.Downloading
                            }
                        }
                    }
                ready?.let(target::insert)
                return result
            }

            /** The category is left: nothing is inserted any more, error states are forgotten, downloads go on. */
            fun close() {
                synchronized(lock) {
                    closed = true
                    selected = null
                    lists -= this
                    if (lists.none { it.categoryId == categoryId }) {
                        activity.update { now ->
                            now.copy(failed = now.failed.filterValues { it.categoryId != categoryId })
                        }
                    }
                }
            }

            private fun deliver(
                model: CatalogModel,
                stored: StoredModel,
            ): ReadyModel {
                delivered = true
                selected = null
                activity.update { it.copy(failed = it.failed - model.id) }
                return ReadyModel(model, stored.version, stored.file)
            }

            /** Under `lock`. The insertion to run after it, when this list still waits for [model]. */
            fun takeIfWaiting(
                model: CatalogModel,
                stored: StoredModel,
            ): (() -> Unit)? {
                if (selected != model.id || delivered) return null
                val ready = deliver(model, stored)
                return { target.insert(ready) }
            }

            /** Under `lock`. */
            fun onFailed(
                model: CatalogModel,
                failure: DownloadFailure,
            ) {
                if (selected == model.id) selected = null
                if (failure == DownloadFailure.NoSpace) messages.trySend(ListEvent.NoSpace)
            }

            fun belongsTo(category: String) = category == categoryId
        }

        private fun online() = connectivity.isOnline.value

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
            activity.update {
                it.copy(downloading = it.downloading + (model.id to 0), failed = it.failed - model.id)
            }
            download.job = scope.launch(io, start = CoroutineStart.LAZY) { run(download) }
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
            if (result is TransferResult.Failed) fail(download, result)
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
                    TransferResult.Failed(DownloadFailure.Network)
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
            val insertions =
                synchronized(lock) {
                    if (download.cancelled) return
                    val file = store.commit(temporary, model.id, model.version)
                    finish(download)
                    lists.mapNotNull { it.takeIfWaiting(model, StoredModel(model.version, file)) }
                }
            insertions.forEach { it() }
        }

        private fun fail(
            download: Download,
            result: TransferResult.Failed,
        ) {
            val model = download.model
            val insertions =
                synchronized(lock) {
                    if (download.cancelled) return
                    finish(download)
                    val stored = store.find(model.id)
                    if (stored != null) {
                        // "Model version updates": the stored version is inserted, no error and no report.
                        lists.mapNotNull { it.takeIfWaiting(model, stored) }
                    } else {
                        diagnostics.log("model_download_failed type=${result.failure} code=${result.status ?: "-"}")
                        val open = lists.filter { it.belongsTo(model.categoryId) }
                        if (open.isNotEmpty()) {
                            val failure = Failure(model.categoryId, result.failure)
                            activity.update { it.copy(failed = it.failed + (model.id to failure)) }
                            open.forEach { it.onFailed(model, result.failure) }
                        }
                        emptyList()
                    }
                }
            insertions.forEach { it() }
        }
    }
