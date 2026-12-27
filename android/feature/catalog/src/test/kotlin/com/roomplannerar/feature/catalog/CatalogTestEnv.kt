package com.roomplannerar.feature.catalog

import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.data.catalog.CatalogImages
import com.roomplannerar.core.data.catalog.CatalogRepository
import com.roomplannerar.core.data.catalog.ModelDownloads
import com.roomplannerar.core.data.catalog.ModelFileStore
import com.roomplannerar.core.data.catalog.ModelInspection
import com.roomplannerar.core.data.catalog.ModelTransfer
import com.roomplannerar.core.data.catalog.RoomSelectionStore
import com.roomplannerar.core.data.connectivity.AppForegroundState
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.asset.AssetFetcher
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal fun id(number: Int) = "00000000-0000-4000-8000-%012d".format(Locale.ROOT, number)

internal val KITCHEN = id(1)
internal val BEDROOM = id(2)
internal val OFFICE = id(3)
internal val CHAIRS = id(11)
internal val TABLES = id(12)
internal val ISLANDS = id(13)
internal val SOFAS = id(14)
internal val ROOM_TYPE = id(21)
internal val MATERIAL_TYPE = id(22)
internal val COLOR_TYPE = id(23)
internal val TAG_KITCHEN = id(31)
internal val TAG_OFFICE = id(32)
internal val TAG_BEDROOM = id(33)
internal val LEATHER = id(41)
internal val WOOD = id(42)
internal val BLACK = id(51)
internal val WHITE = id(52)

private const val HOST = "https://api.test"
private const val TIMEOUT = 5_000L

/** The bytes served for a model: what the inspector of the tests accepts. */
private fun modelBytes(number: Int) = "model $number".toByteArray()

private fun sha256(bytes: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }

/** A model of the catalog of a test. */
internal data class Item(
    val number: Int,
    val name: String = "Model $number",
    val category: String = CHAIRS,
    val tags: List<String> = listOf(TAG_KITCHEN),
    val surface: String = "floor",
    val holds: Boolean = false,
    val standsOn: Boolean = false,
    val version: Long = 1,
) {
    val id get() = id(number)

    @Suppress("StringShouldBeRawString")
    fun json(): String {
        val bytes = modelBytes(number)
        val file =
            "{\"url\":\"$HOST/model/$number\",\"format\":\"glb\",\"sizeBytes\":${bytes.size}," +
                "\"sha256\":\"${sha256(bytes)}\"}"
        val tagList = tags.joinToString(",") { "\"$it\"" }
        return "{\"id\":\"$id\",\"name\":\"$name\",\"version\":$version,\"categoryId\":\"$category\"," +
            "\"tagIds\":[$tagList],\"placement\":{\"surface\":\"$surface\",\"canHoldItems\":$holds," +
            "\"canBePlacedOnItem\":$standsOn},\"files\":{\"android\":$file}}"
    }
}

internal val defaultItems =
    listOf(
        Item(101, "Oslo chair"),
        Item(102, "Bergen chair", tags = listOf(TAG_KITCHEN, LEATHER, BLACK)),
        Item(103, "Tromso chair", tags = listOf(TAG_BEDROOM, WOOD, WHITE)),
        Item(104, "Alta table", category = TABLES),
        Item(105, "Narvik sofa", category = SOFAS, tags = listOf(TAG_BEDROOM)),
    )

private fun room(
    id: String,
    name: String,
    tag: String,
    categories: List<String>,
    active: Boolean = true,
) = """{"id":"$id","name":"$name","active":$active,"tagId":"$tag",""" +
    """"categoryIds":[${categories.joinToString(",") { "\"$it\"" }}]}"""

private fun category(
    id: String,
    name: String,
    active: Boolean = true,
) = """{"id":"$id","name":"$name","active":$active}"""

internal fun menuJson(bedroomActive: Boolean = true): String {
    val rooms =
        listOf(
            room(OFFICE, "Home office", TAG_OFFICE, listOf(CHAIRS), active = false),
            room(KITCHEN, "Kitchen", TAG_KITCHEN, listOf(CHAIRS, TABLES, ISLANDS, SOFAS)),
            room(BEDROOM, "Bedroom", TAG_BEDROOM, listOf(SOFAS), active = bedroomActive),
        )
    val categories =
        listOf(
            category(CHAIRS, "Chairs"),
            category(TABLES, "Tables"),
            category(ISLANDS, "Islands", active = false),
            category(SOFAS, "Sofas"),
        )
    return """{"rooms":[${rooms.joinToString(",")}],"categories":[${categories.joinToString(",")}]}"""
}

private fun tagsJson(): String {
    fun type(
        id: String,
        name: String,
        room: Boolean = false,
    ) = """{"id":"$id","name":"$name","isRoom":$room}"""

    fun tag(
        id: String,
        name: String,
        type: String,
    ) = """{"id":"$id","name":"$name","typeId":"$type"}"""

    val types = listOf(type(ROOM_TYPE, "Room", true), type(MATERIAL_TYPE, "Material"), type(COLOR_TYPE, "Color"))
    val tags =
        listOf(
            tag(TAG_KITCHEN, "kitchen", ROOM_TYPE),
            tag(TAG_OFFICE, "home office", ROOM_TYPE),
            tag(TAG_BEDROOM, "bedroom", ROOM_TYPE),
            tag(LEATHER, "leather", MATERIAL_TYPE),
            tag(WOOD, "wood", MATERIAL_TYPE),
            tag(BLACK, "black", COLOR_TYPE),
            tag(WHITE, "white", COLOR_TYPE),
        )
    return """{"tagTypes":[${types.joinToString(",")}],"tags":[${tags.joinToString(",")}]}"""
}

internal fun snapshot(
    items: List<Item> = defaultItems,
    menu: String = menuJson(),
    withTags: Boolean = true,
): LaunchSnapshot =
    LaunchSnapshot(
        mapOf(
            LaunchPart.Menu to menu,
            LaunchPart.Models to """{"models":[${items.joinToString(",") { it.json() }}]}""",
            LaunchPart.Tags to tagsJson(),
        ).filterKeys { withTags || it != LaunchPart.Tags }
            .mapValues { (_, body) -> PartSlot(body.toByteArray(), null, true, null) },
    )

/** No documents at all: offline or a failing server. */
internal fun emptySnapshot(failure: PartFailure): LaunchSnapshot =
    LaunchSnapshot(
        listOf(LaunchPart.Menu, LaunchPart.Models, LaunchPart.Tags)
            .associateWith { PartSlot(null, null, false, failure) },
    )

internal class FakeConnectivity(
    online: Boolean,
) : ConnectivityMonitor {
    override val isOnline = MutableStateFlow(online)

    override fun refresh() = Unit
}

internal class FakeData(
    initial: LaunchSnapshot?,
) : LaunchData {
    override val snapshot = MutableStateFlow(initial)
    override val attemptActive = MutableStateFlow(false)
    var refreshes = 0

    override suspend fun refresh(): LaunchSnapshot {
        refreshes++
        return checkNotNull(snapshot.value)
    }
}

/**
 * The real catalog classes over documents given by the test and a canned HTTP client. [hold] keeps a model download
 * open until [release].
 */
internal class CatalogTestEnv(
    private val directory: File,
    initial: LaunchSnapshot? = snapshot(),
    online: Boolean = true,
) : AutoCloseable {
    val monitor = FakeConnectivity(online)
    val data = FakeData(initial)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Paths asked from the server. */
    val requests = CopyOnWriteArrayList<String>()
    private val gates = ConcurrentHashMap<String, CountDownLatch>()
    val failing = ConcurrentHashMap<String, Int>()

    /** Free bytes on the device. */
    @Volatile
    var freeSpace = Long.MAX_VALUE

    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor(Interceptor { chain -> serve(chain) })
            .build()

    private var roomId: String? = null
    val rooms =
        object : RoomSelectionStore {
            override fun read() = roomId

            override fun write(roomId: String) {
                this@CatalogTestEnv.roomId = roomId
            }
        }
    private val foreground =
        object : AppForegroundState {
            override val isForeground = MutableStateFlow(true)
        }

    val repository =
        CatalogRepository(
            data,
            rooms,
            ManualRetryPolicy(monitor),
            ApiOrigin.of(HOST),
            scope,
            Dispatchers.IO,
        )
    private val images =
        CatalogImages(
            File(directory, "pictures"),
            AssetFetcher(client),
            monitor,
            ReconnectRetryCoordinator(monitor, foreground, scope),
            repository.picturesInUse,
            scope,
            Dispatchers.IO,
        )

    /** A new one stands for a new process: the files stay, the running downloads do not. */
    var downloads = newDownloads()

    fun newDownloads(): ModelDownloads {
        val store = ModelFileStore(File(directory, "models")) { freeSpace }
        return ModelDownloads(
            ModelTransfer(AssetFetcher(client), store, { ModelInspection.Ready }),
            store,
            monitor,
            { },
            scope,
            Dispatchers.IO,
        )
    }

    private fun serve(chain: Interceptor.Chain): Response {
        val path = chain.request().url.encodedPath
        requests += path
        gates[path]?.let { if (!it.await(TIMEOUT, TimeUnit.MILLISECONDS)) throw IOException("never released") }
        val code = failing[path] ?: 200
        val body = modelBytes(path.substringAfterLast('/').toIntOrNull() ?: 0)
        return Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("canned")
            .body(body.toResponseBody())
            .build()
    }

    fun hold(number: Int) {
        gates["/model/$number"] = CountDownLatch(1)
    }

    fun release(number: Int) {
        gates.remove("/model/$number")?.countDown()
    }

    /** Puts the file of a model on the device, as an earlier run did. */
    fun store(
        number: Int,
        version: Long = 1,
    ) {
        val models = File(directory, "models").apply { mkdirs() }
        val temporary = File(directory, "seed").apply { writeBytes(modelBytes(number)) }
        ModelFileStore(models).commit(temporary, id(number), version)
        downloads = newDownloads()
    }

    fun catalogViewModel() = CatalogViewModel(repository, images)

    fun categoryViewModel(
        categoryId: String = CHAIRS,
        roomId: String? = KITCHEN,
        saved: SavedStateHandle =
            SavedStateHandle(mapOf(CATEGORY_ID_KEY to categoryId, ROOM_ID_KEY to roomId)),
    ) = CategoryViewModel(saved, repository, downloads, images)

    override fun close() {
        gates.values.forEach { it.countDown() }
        scope.cancel()
    }
}

/** Waits for a state on real threads. */
internal fun <T> kotlinx.coroutines.flow.StateFlow<T>.await(predicate: (T) -> Boolean): T =
    runBlocking { withTimeout(TIMEOUT) { first(predicate) } }
