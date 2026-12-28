package com.roomplannerar.core.data.guide

import com.roomplannerar.core.data.catalog.AssetUrlRule
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.generated.infrastructure.Serializer
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import com.roomplannerar.core.network.generated.model.GuideTopic as TopicDto

/** The sections of the menu, in its order. */
enum class GuideSection { Designs, Scans }

/** A topic that may be shown. */
data class GuideTopic(
    val id: String,
    val section: GuideSection,
    val title: String,
    val iconUrl: String?,
    val videoUrl: String,
)

sealed interface GuideState {
    data object Loading : GuideState

    data object Offline : GuideState

    data object Error : GuideState

    /** The topics for Android, by section and then by position. May be empty. */
    data class Content(
        val topics: List<GuideTopic>,
    ) : GuideState
}

/** The guide over the launch documents: it never requests anything itself. */
class GuideRepository
    @Inject
    constructor(
        private val launchData: LaunchData,
        private val retryPolicy: ManualRetryPolicy,
        origin: ApiOrigin,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val urls = AssetUrlRule(origin)

        /** The last snapshot read and its topics: each is decoded once. */
        @Volatile
        private var decoded: Pair<LaunchSnapshot, List<GuideTopic>?>? = null

        /** New content applied in the session arrives as a new state. */
        val state: Flow<GuideState> =
            combine(launchData.snapshot, launchData.attemptActive) { _, attemptActive ->
                // Read here, not taken from the parameter: the end of an attempt must not overtake its own result.
                val snapshot = launchData.snapshot.value
                val topics = snapshot?.let(::topicsOf)
                when {
                    topics != null -> GuideState.Content(topics)
                    snapshot == null || attemptActive -> GuideState.Loading
                    snapshot.slots[LaunchPart.Guide]?.failure == PartFailure.Offline -> GuideState.Offline
                    else -> GuideState.Error
                }
            }.distinctUntilChanged()
                .flowOn(io)

        /**
         * "Retry": one attempt of the launch loader, or [ManualRetryDecision.StillOffline] without a connection.
         * After a server error the attempt is made also then ([onStillOffline] is called first): it sends nothing, but
         * turns the failure into an offline one, which the loader retries by itself when the connection returns.
         */
        suspend fun retry(onStillOffline: () -> Unit = {}): ManualRetryDecision {
            val decision = retryPolicy.onManualRetry()
            if (decision == ManualRetryDecision.Proceed) {
                launchData.refresh()
            } else {
                onStillOffline()
                val failure =
                    launchData.snapshot.value
                        ?.slots
                        ?.get(LaunchPart.Guide)
                        ?.failure
                if (failure == PartFailure.Server) launchData.refresh()
            }
            return decision
        }

        private fun topicsOf(snapshot: LaunchSnapshot): List<GuideTopic>? {
            decoded?.let { (of, topics) -> if (of === snapshot) return topics }
            return snapshot.body(LaunchPart.Guide)?.let(::parse).also { decoded = snapshot to it }
        }

        /**
         * A topic without a title, a known section or a video at a valid URL is skipped, as is one that does not
         * decode (a position outside `Int`); the others stay. Null when the document itself does not decode.
         */
        private fun parse(body: ByteArray): List<GuideTopic>? =
            decode(body)
                ?.filter { topic -> topic.platforms?.contains(PLATFORM) != false }
                // Stable: the order of the document for equal positions. A topic without one follows the others.
                ?.sortedWith(compareBy(nullsLast<Int>()) { it.position })
                ?.mapNotNull { topic ->
                    val section = SECTIONS[topic.section] ?: return@mapNotNull null
                    val title = topic.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val video = urls.accept(topic.videoUrl) ?: return@mapNotNull null
                    GuideTopic(topic.id.toString(), section, title, urls.accept(topic.iconUrl), video)
                }?.distinctBy { it.id }
                ?.sortedBy { it.section }

        /** Topic by topic: one that the generated model cannot hold must not take the others with it. */
        private fun decode(body: ByteArray): List<TopicDto>? =
            try {
                Serializer.kotlinxSerializationJson
                    .parseToJsonElement(body.decodeToString())
                    .jsonObject
                    .getValue("topics")
                    .jsonArray
                    .mapNotNull(::decodeTopic)
            } catch (
                @Suppress("SwallowedException") failure: IllegalArgumentException, // includes SerializationException
            ) {
                null
            } catch (
                @Suppress("SwallowedException") failure: NoSuchElementException,
            ) {
                null
            }

        private fun decodeTopic(element: JsonElement): TopicDto? =
            try {
                Serializer.kotlinxSerializationJson.decodeFromJsonElement<TopicDto>(element)
            } catch (
                @Suppress("SwallowedException") failure: IllegalArgumentException,
            ) {
                null
            }

        private companion object {
            const val PLATFORM = "android"
            val SECTIONS = mapOf("designs" to GuideSection.Designs, "scans" to GuideSection.Scans)
        }
    }
