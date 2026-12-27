package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.launch.FakeMonitor
import com.roomplannerar.core.network.asset.AssetFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** The real downloader, store and HTTP client against a local server. */
internal class DownloadFixture(
    private val directory: File,
    inspector: ModelFileInspector = GlbHeaderInspector(),
    sinks: FileSinks = SyncedFileSinks,
    usableSpace: (File) -> Long = File::getUsableSpace,
    client: OkHttpClient = OkHttpClient(),
    val monitor: FakeMonitor = FakeMonitor(true),
) : AutoCloseable {
    val server = AssetServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = ModelFileStore(directory, usableSpace)

    /** Stands for the main thread: selections and insertions happen here. */
    val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    val log = CopyOnWriteArrayList<String>()
    val inserted = CopyOnWriteArrayList<ReadyModel>()
    val downloads =
        ModelDownloads(
            ModelTransfer(AssetFetcher(client), store, inspector, sinks),
            store,
            monitor,
            { log += it },
            scope,
            Dispatchers.IO,
        )

    /** A list whose screen inserts what gets ready. */
    fun list(category: String = CHAIRS) = downloads.openList(category).also { consume(it) }

    fun consume(list: ModelDownloads.ModelList) = scope.launch(main) { list.insertWhenReady { inserted += it } }

    fun ModelDownloads.ModelList.tap(model: CatalogModel): SelectResult = runBlocking(main) { select(model) }

    /** Lets the main thread run what is queued on it. */
    fun drain() = runBlocking(main) {}

    fun model(
        number: Int,
        category: String = CHAIRS,
        version: Long = 1,
        bytes: ByteArray = glb(number),
        serve: Served = Served(bytes),
        path: String = "/$number/v$version/model.glb",
    ): Pair<CatalogModel, Served> {
        server.serve(path, serve)
        val spec = ModelFileSpec(server.url(path), bytes.size.toLong(), sha256(bytes))
        val placement = Placement(Surface.Floor, canHoldItems = false, canBePlacedOnItem = false)
        val model =
            CatalogModel(uuid(number), "Model $number", version, category, emptySet(), null, placement, spec)
        return model to serve
    }

    fun temporaryFiles() = directory.list().orEmpty().filter { it.endsWith(".tmp") }

    fun await(
        list: ModelDownloads.ModelList,
        model: CatalogModel,
        predicate: (ModelCardState) -> Boolean,
    ): ModelCardState =
        runBlocking {
            withTimeout(
                TIMEOUT,
            ) { list.cards(listOf(model)).first { predicate(it.getValue(model.id)) }.getValue(model.id) }
        }

    fun awaitDownloaded(
        list: ModelDownloads.ModelList,
        model: CatalogModel,
    ) {
        await(list, model) { it == ModelCardState.Downloaded }
    }

    fun awaitFailed(
        list: ModelDownloads.ModelList,
        model: CatalogModel,
    ) = (await(list, model) { it is ModelCardState.Failed } as ModelCardState.Failed).failure

    fun card(
        list: ModelDownloads.ModelList,
        model: CatalogModel,
    ) = await(list, model) { true }

    fun until(predicate: () -> Boolean) {
        val end = System.nanoTime() + TIMEOUT * 1_000_000
        while (!predicate()) {
            check(System.nanoTime() < end) { "condition not reached" }
            Thread.sleep(2)
        }
    }

    fun assertInserted(vararg models: CatalogModel) {
        until { inserted.size >= models.size }
        assertEquals(models.map { it.id }, inserted.map { it.model.id })
    }

    override fun close() {
        scope.cancel()
        server.close()
        main.close()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
