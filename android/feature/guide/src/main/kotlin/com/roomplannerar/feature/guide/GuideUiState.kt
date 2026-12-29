package com.roomplannerar.feature.guide

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.guide.GuideSection
import kotlinx.collections.immutable.ImmutableList

/** The menu of the guide (`docs/design/screens/user-guide.md`, section 2). */
@Immutable
sealed interface GuideUiState {
    /** Nothing is known yet: an empty screen for a moment. */
    data object Starting : GuideUiState

    data object Loading : GuideUiState

    data class Offline(
        val stillOffline: Boolean = false,
    ) : GuideUiState

    data object Error : GuideUiState

    /** A valid guide with nothing to show on this device. */
    data object Empty : GuideUiState

    /** Only sections that have topics. */
    data class Content(
        val sections: ImmutableList<SectionUi>,
    ) : GuideUiState
}

@Immutable
data class SectionUi(
    val section: GuideSection,
    val topics: ImmutableList<TopicUi>,
)

@Immutable
data class TopicUi(
    val id: String,
    val title: String,
    val iconUrl: String? = null,
)

sealed interface GuideAction {
    data object Back : GuideAction

    data object Retry : GuideAction

    data object OpenPrivacy : GuideAction

    data class OpenTopic(
        val topicId: String,
    ) : GuideAction
}
