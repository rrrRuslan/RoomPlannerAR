package com.roomplannerar.feature.onboarding

import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.guide.GuideRepository
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.data.launch.StartFlow
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.launch.LaunchPart
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

private const val HOST = "https://api.roomplannerar.invalid"

internal fun topic(
    number: Int,
    section: String = "designs",
    title: String = "Topic $number",
    video: String = "$HOST/video/$number",
): String =
    """{"id":"${topicId(number)}","section":"$section","title":"$title","position":$number,""" +
        """"videoUrl":"$video"}"""

internal fun topicId(number: Int) = "00000000-0000-4000-8000-${number.toString().padStart(12, '0')}"

internal fun snapshot(vararg topics: String): LaunchSnapshot {
    val body = "{\"topics\":[${topics.joinToString(",")}]}".toByteArray()
    return LaunchSnapshot(mapOf(LaunchPart.Guide to PartSlot(body, null, true, null)))
}

/** The completion mark; [fails] makes every write a silent failure, like the file one. */
internal class FakeFlag : LocalFlag {
    var value = false
    var fails = false
    var writes = 0

    override fun isSet() = value

    override fun set(value: Boolean) {
        writes++
        if (!fails) this.value = value
    }
}

/** The real start flow and guide repository over fake launch data. */
internal class OnboardingTestEnv(
    initial: LaunchSnapshot? = snapshot(topic(1), topic(2)),
) {
    val data =
        object : LaunchData {
            override val snapshot = MutableStateFlow(initial)
            override val attemptActive = MutableStateFlow(false)

            override suspend fun refresh(): LaunchSnapshot = error("Onboarding requests nothing")
        }
    val flow = StartFlow()
    val completed = FakeFlag()
    private val repository =
        GuideRepository(data, mockk<ManualRetryPolicy>(), ApiOrigin.of(HOST), Dispatchers.Unconfined)

    fun viewModel() = OnboardingViewModel(flow, repository, completed, Dispatchers.Unconfined)
}
