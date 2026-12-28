package com.roomplannerar.core.data.guide

import com.roomplannerar.core.data.catalog.AssetUrlRule
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.generated.infrastructure.Serializer
import com.roomplannerar.core.network.generated.model.GuideContent
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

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

        /** New content applied in the session arrives as a new state. */
        val state: Flow<GuideState> =
            combine(
                launchData.snapshot.map { snapshot -> snapshot to snapshot?.body(LaunchPart.Guide)?.let(::parse) },
                launchData.attemptActive,
            ) { (snapshot, topics), attemptActive ->
                when {
                    topics != null -> GuideState.Content(topics)
                    snapshot == null || attemptActive -> GuideState.Loading
                    snapshot.slots[LaunchPart.Guide]?.failure == PartFailure.Offline -> GuideState.Offline
                    else -> GuideState.Error
                }
            }.distinctUntilChanged()
                .flowOn(io)

        /** "Retry": one attempt of the launch loader, or [ManualRetryDecision.StillOffline] without a connection. */
        suspend fun retry(): ManualRetryDecision {
            val decision = retryPolicy.onManualRetry()
            if (decision == ManualRetryDecision.Proceed) launchData.refresh()
            return decision
        }

        /**
         * A topic without a title, a known section or a video at a valid URL is skipped; the others stay. The body
         * already passed the structure check of the launch loader.
         */
        private fun parse(body: ByteArray): List<GuideTopic> =
            Serializer.kotlinxSerializationJson
                .decodeFromString<GuideContent>(body.decodeToString())
                .topics
                .filter { topic -> topic.platforms?.contains(PLATFORM) != false }
                // Stable: the order of the document for equal positions. A topic without one follows the others.
                .sortedWith(compareBy(nullsLast<Int>()) { it.position })
                .mapNotNull { topic ->
                    val section = SECTIONS[topic.section] ?: return@mapNotNull null
                    val title = topic.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val video = urls.accept(topic.videoUrl) ?: return@mapNotNull null
                    GuideTopic(topic.id.toString(), section, title, urls.accept(topic.iconUrl), video)
                }.distinctBy { it.id }
                .sortedBy { it.section }

        private companion object {
            const val PLATFORM = "android"
            val SECTIONS = mapOf("designs" to GuideSection.Designs, "scans" to GuideSection.Scans)
        }
    }
