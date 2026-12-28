package com.roomplannerar.feature.guide

import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.connectivity.AppForegroundState
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.guide.GuideRepository
import com.roomplannerar.core.data.images.PictureStore
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.asset.AssetFetcher
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import okhttp3.OkHttpClient
import java.io.File
import kotlin.time.TimeSource

private const val HOST = "https://api.roomplannerar.invalid"

internal fun topicJson(
    id: Int,
    title: String,
    section: String = "designs",
): String =
    """{"id":"${topicId(id)}","section":"$section","title":"$title","position":$id,""" +
        """"videoUrl":"$HOST/video/$id"}"""

internal fun topicId(number: Int) = "00000000-0000-4000-8000-${number.toString().padStart(12, '0')}"

internal val defaultTopics =
    listOf(
        topicJson(1, "Placing your first model"),
        topicJson(2, "Saving and restoring a design"),
        topicJson(3, "Corner capture", section = "scans"),
    )

internal fun guideSnapshot(
    topics: List<String>? = defaultTopics,
    failure: PartFailure = PartFailure.Server,
): LaunchSnapshot {
    val body = topics?.let { "{\"topics\":[${it.joinToString(",")}]}".toByteArray() }
    return LaunchSnapshot(
        mapOf(LaunchPart.Guide to PartSlot(body, null, body != null, if (body == null) failure else null)),
    )
}

internal class FakeData(
    initial: LaunchSnapshot?,
) : LaunchData {
    override val snapshot = MutableStateFlow(initial)
    override val attemptActive = MutableStateFlow(false)
    var refreshCount = 0
    var onRefresh: () -> Unit = {}

    override suspend fun refresh(): LaunchSnapshot {
        refreshCount++
        onRefresh()
        return snapshot.value!!
    }
}

internal class FakeConnectivity(
    online: Boolean = true,
) : ConnectivityMonitor {
    override val isOnline = MutableStateFlow(online)

    override fun refresh() = Unit
}

/** The real repository and icon store over fake launch data; no icon is requested by the default topics. */
internal class GuideTestEnv(
    directory: File,
    snapshot: LaunchSnapshot? = guideSnapshot(),
    io: CoroutineDispatcher = Dispatchers.Unconfined,
) : AutoCloseable {
    val data = FakeData(snapshot)
    val connectivity = FakeConnectivity()

    /** What the device says now; the checks are counted. */
    var profile = DeviceCapabilityProfile(ArSupport.SUPPORTED)
    var checks = 0

    /** When set, the profile is not read until it completes. */
    var profileGate: CompletableDeferred<Unit>? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val foreground =
        object : AppForegroundState {
            override val isForeground = MutableStateFlow(true)
        }
    private val repository = GuideRepository(data, ManualRetryPolicy(connectivity), ApiOrigin.of(HOST), io)
    private val icons =
        PictureStore(
            File(directory, "icons"),
            AssetFetcher(OkHttpClient()),
            connectivity,
            ReconnectRetryCoordinator(connectivity, foreground, scope),
            scope,
            io,
        )

    fun viewModel() =
        GuideViewModel(
            repository,
            DeviceCapabilityChecker {
                checks++
                profileGate?.await()
                profile
            },
            connectivity,
            icons,
        )

    /** The videos of the players opened, newest last. */
    val players = mutableListOf<FakeVideoPlayer>()

    /** [scheduler] is the clock of a test on virtual time. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun playerViewModel(
        savedState: SavedStateHandle,
        scheduler: TestCoroutineScheduler? = null,
    ) = PlayerViewModel(
        savedState,
        repository,
        connectivity,
        { FakeVideoPlayer().also { players += it } },
        scheduler?.timeSource ?: TimeSource.Monotonic,
    )

    fun playerViewModel(topicId: String) = playerViewModel(SavedStateHandle(mapOf(TOPIC_ID_ARG to topicId)))

    override fun close() = scope.cancel()
}
