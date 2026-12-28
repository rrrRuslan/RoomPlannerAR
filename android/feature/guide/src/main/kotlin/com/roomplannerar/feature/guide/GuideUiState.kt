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

    /**
     * A valid guide with nothing to show on this device. [profilePending]: the device has not said yet whether it
     * offers scans, so topics may still appear.
     */
    data class Empty(
        val profilePending: Boolean = false,
    ) : GuideUiState

    /** Only sections that have topics. */
    data class Content(
        val sections: ImmutableList<SectionUi>,
        val profilePending: Boolean = false,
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

/** The player of one section, on one of its topics. */
@Immutable
data class PlayerUiState(
    val section: GuideSection,
    val title: String,
    /** From 1. */
    val position: Int,
    val total: Int,
)

/** Nothing else is coming by itself that could bring a missing topic. */
internal val GuideUiState.isSettled: Boolean
    get() =
        when (this) {
            GuideUiState.Starting, GuideUiState.Loading -> false
            is GuideUiState.Offline, GuideUiState.Error -> true
            is GuideUiState.Empty -> !profilePending
            is GuideUiState.Content -> !profilePending
        }

/** The topics of the section of [topicId] as the menu has them now, on that topic; null when it is not there. */
internal fun GuideUiState.playerAt(topicId: String): PlayerUiState? {
    val sections = (this as? GuideUiState.Content)?.sections ?: return null
    return sections.firstNotNullOfOrNull { section ->
        val index = section.topics.indexOfFirst { it.id == topicId }
        if (index < 0) {
            null
        } else {
            PlayerUiState(section.section, section.topics[index].title, index + 1, section.topics.size)
        }
    }
}

sealed interface GuideAction {
    data object Back : GuideAction

    data object Retry : GuideAction

    data class OpenTopic(
        val topicId: String,
    ) : GuideAction
}
