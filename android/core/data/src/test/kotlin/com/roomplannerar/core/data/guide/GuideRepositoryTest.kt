package com.roomplannerar.core.data.guide

import app.cash.turbine.test
import com.roomplannerar.core.data.catalog.FakeLaunchData
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.CachedPart
import com.roomplannerar.core.data.launch.FakeCache
import com.roomplannerar.core.data.launch.FakeForeground
import com.roomplannerar.core.data.launch.FakeMonitor
import com.roomplannerar.core.data.launch.LaunchClock
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.data.launch.validBody
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.LaunchTransport
import com.roomplannerar.core.network.launch.TransportFailure
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

private const val HOST = "https://api.roomplannerar.invalid"

/** The guide over the real launch loader. */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideRepositoryTest {
    private val monitor = FakeMonitor(true)
    private val cache = FakeCache()
    private var guide = contractExample()
    private var failure: TransportResult? = null
    private var guideRequests = 0

    private fun contractExample() =
        Json
            .parseToJsonElement(File("../../../contracts/examples/guide.json").readText())
            .jsonObject
            .getValue("value")
            .toString()

    private fun topic(
        number: Int,
        section: String? = "designs",
        title: String? = "Topic $number",
        video: String? = "$HOST/api/v1/assets/video-$number",
        position: Int? = number,
        extra: String = "",
    ): String {
        val fields =
            listOfNotNull(
                """"id":"00000000-0000-4000-8000-${number.toString().padStart(12, '0')}"""",
                section?.let { """"section":"$it"""" },
                title?.let { """"title":"$it"""" },
                video?.let { """"videoUrl":"$it"""" },
                position?.let { """"position":$it""" },
            )
        return "{${fields.joinToString(",")}$extra}"
    }

    private fun content(vararg topics: String) = """{"topics":[${topics.joinToString(",")}]}"""

    private fun TestScope.settle() {
        advanceTimeBy(20_000)
        runCurrent()
    }

    private class Fixture(
        val loader: LaunchDataLoader,
        val repository: GuideRepository,
    )

    /** The loader lives in the background scope, which `advanceUntilIdle` does not wait for. */
    private fun TestScope.launchApp(): Fixture {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val foreground = FakeForeground()
        val coordinator = ReconnectRetryCoordinator(monitor, foreground, backgroundScope)
        val transport =
            LaunchTransport { part, _ ->
                if (part == LaunchPart.Guide) guideRequests++
                failure ?: TransportResult.Ok(
                    if (part == LaunchPart.Guide) guide.toByteArray() else validBody(part),
                    null,
                )
            }
        val clock =
            object : LaunchClock {
                override fun nanoTime() = testScheduler.currentTime * 1_000_000

                override fun currentTimeMillis() = testScheduler.currentTime
            }
        val loader =
            LaunchDataLoader(
                transport,
                cache,
                monitor,
                foreground,
                coordinator,
                clock,
                {},
                backgroundScope,
                dispatcher,
            )
        val repository = GuideRepository(loader, ManualRetryPolicy(monitor), ApiOrigin.of(HOST), dispatcher)
        loader.start()
        return Fixture(loader, repository)
    }

    private suspend fun GuideRepository.titles() = (state.first() as GuideState.Content).topics.map { it.title }

    @Test
    fun userGuide_guideMenuSections_bothSectionsAndTopicsForIosOnlyOfTheContractExample() =
        runTest {
            val app = launchApp()
            settle()
            val topics = (app.repository.state.first() as GuideState.Content).topics
            assertEquals(
                listOf(
                    GuideSection.Designs to "Placing your first model",
                    GuideSection.Designs to "Saving and restoring a design",
                    GuideSection.Scans to "Corner capture",
                ),
                topics.map { it.section to it.title },
            )
            assertEquals(
                "$HOST/api/v1/assets/66666666-6666-4666-8666-000000000401",
                topics.first().iconUrl,
            )
        }

    @Test
    fun userGuide_guideMenuSections_orderByPositionThenByTheDocumentWithScansAfterDesigns() =
        runTest {
            guide =
                content(
                    topic(1, section = "scans", position = 0),
                    topic(2, position = 5),
                    topic(3, position = 1),
                    topic(4, position = 1),
                )
            val app = launchApp()
            settle()
            assertEquals(listOf("Topic 3", "Topic 4", "Topic 2", "Topic 1"), app.repository.titles())
        }

    @Test
    fun userGuide_guideMenuSections_topicsWithoutAPositionFollowTheOthersOfTheirSection() =
        runTest {
            guide =
                content(
                    topic(1, position = null),
                    topic(2, section = "scans", position = null),
                    topic(3, position = 7),
                    topic(4, position = null),
                    topic(5, section = "scans", position = 2),
                    topic(6, position = 0),
                )
            val app = launchApp()
            settle()
            assertEquals(
                listOf("Topic 6", "Topic 3", "Topic 1", "Topic 4", "Topic 5", "Topic 2"),
                app.repository.titles(),
            )
        }

    @Test
    fun userGuide_guideMenuSections_topicWithAPositionBeyondIntIsSkipped() =
        runTest {
            guide = content(topic(1), topic(2, position = null, extra = ""","position":3000000000"""))
            val app = launchApp()
            settle()
            assertEquals(listOf("Topic 1"), app.repository.titles())
        }

    @Test
    fun userGuide_guideMenuStates_retryAfterAServerErrorOfflineIsRetriedWhenTheConnectionReturns() =
        runTest {
            failure = TransportResult.Failed(TransportFailure.HttpStatus, 500)
            val app = launchApp()
            val states = mutableListOf<GuideState>()
            backgroundScope.launch { app.repository.state.collect { states += it } }
            settle()
            assertEquals(GuideState.Error, states.last())

            monitor.state.value = false
            var told = false
            backgroundScope.launch { app.repository.retry { told = true } }
            settle()
            assertEquals(true, told)
            assertEquals(GuideState.Offline, states.last())

            failure = null
            states.clear()
            monitor.state.value = true
            settle()

            assertEquals(GuideState.Loading, states.first())
            assertEquals(3, (states.last() as GuideState.Content).topics.size)
        }

    @Test
    fun userGuide_guideMenuStates_theEndOfAnAttemptDoesNotOvertakeItsResult() =
        runTest {
            val failed = LaunchSnapshot(mapOf(LaunchPart.Guide to PartSlot(null, null, false, PartFailure.Server)))
            val loaded =
                LaunchSnapshot(
                    mapOf(LaunchPart.Guide to PartSlot(content(topic(1)).toByteArray(), null, true, null)),
                )
            val data = FakeLaunchData(failed)
            data.attemptActive.value = true
            val repository =
                GuideRepository(
                    data,
                    ManualRetryPolicy(monitor),
                    ApiOrigin.of(HOST),
                    StandardTestDispatcher(testScheduler),
                )
            repository.state.test {
                assertEquals(GuideState.Loading, awaitItem())
                data.snapshot.value = loaded
                data.attemptActive.value = false
                assertEquals(1, (awaitItem() as GuideState.Content).topics.size)
                expectNoEvents()
            }
        }

    @Test
    fun userGuide_guideMenuSections_invalidTopicIsSkipped() =
        runTest {
            guide =
                content(
                    topic(1),
                    topic(2, title = null),
                    topic(3, title = " "),
                    topic(4, section = "tours"),
                    topic(5, section = null),
                    topic(6, video = null),
                    topic(7, video = "file:///sdcard/video.mp4"),
                    topic(8, video = "content://media/1"),
                    topic(9, video = "data:video/mp4;base64,AA"),
                    topic(10, video = "http://api.roomplannerar.invalid/v"),
                    topic(11, extra = ""","iconUrl":"file:///icon.png""""),
                    topic(12, extra = ""","platforms":["android","web"]"""),
                )
            val app = launchApp()
            settle()
            val topics = (app.repository.state.first() as GuideState.Content).topics
            assertEquals(listOf("Topic 1", "Topic 11", "Topic 12"), topics.map { it.title })
            assertEquals(null, topics[1].iconUrl) // a bad icon address does not hide the topic
        }

    @Test
    fun userGuide_guideMenuSections_freshContentWithOneInvalidTopicReplacesTheCache() =
        runTest {
            cache.parts[LaunchPart.Guide] = CachedPart(content(topic(1)).toByteArray(), null)
            guide = content(topic(2), topic(3, title = null))
            val app = launchApp()
            settle()
            assertEquals(listOf("Topic 2"), app.repository.titles())
            assertEquals(
                guide,
                cache.parts
                    .getValue(LaunchPart.Guide)
                    .body
                    .decodeToString(),
            )
        }

    @Test
    fun userGuide_guideMenuStates_contentFromCacheOffline() =
        runTest {
            cache.parts[LaunchPart.Guide] = CachedPart(content(topic(1)).toByteArray(), null)
            monitor.state.value = false
            val app = launchApp()
            settle()
            assertEquals(listOf("Topic 1"), app.repository.titles())
            assertEquals(0, guideRequests)
        }

    @Test
    fun userGuide_guideMenuStates_firstOpenWhileLaunchDataIsLoading() =
        runTest {
            val app = launchApp()
            app.repository.state.test {
                assertEquals(GuideState.Loading, awaitItem())
                settle()
                assertEquals(3, (expectMostRecentItem() as GuideState.Content).topics.size)
            }
        }

    @Test
    fun userGuide_guideMenuStates_unavailableOfflineWithoutCacheThenLoadsAfterTheConnectionReturns() =
        runTest {
            monitor.state.value = false
            val app = launchApp()
            settle()
            assertEquals(GuideState.Offline, app.repository.state.first())
            assertEquals(ManualRetryDecision.StillOffline, app.repository.retry())
            assertEquals(0, guideRequests)

            monitor.state.value = true
            settle()

            assertEquals(3, app.repository.titles().size)
            assertEquals(1, guideRequests)
        }

    @Test
    fun userGuide_guideMenuStates_aFailedLoadAfterTheConnectionReturnsIsAnError() =
        runTest {
            monitor.state.value = false
            val app = launchApp()
            settle()
            failure = TransportResult.Failed(TransportFailure.HttpStatus, 500)
            monitor.state.value = true
            settle()
            assertEquals(GuideState.Error, app.repository.state.first())
        }

    @Test
    fun userGuide_guideMenuStates_unavailableAfterAServerErrorOrInvalidContentAndRetrySucceeds() =
        runTest {
            guide = """{"topics":7}"""
            val app = launchApp()
            settle()
            assertEquals(GuideState.Error, app.repository.state.first())

            guide = content(topic(1))
            val states = MutableStateFlow(emptyList<GuideState>())
            backgroundScope.launch { app.repository.state.collect { states.value += it } }
            runCurrent()
            val retry = launch { app.repository.retry() } // the operation of the launch data, not a request of its own
            settle()
            retry.join()

            assertEquals(
                listOf(GuideState.Error, GuideState.Loading),
                states.value.dropLast(1),
            )
            assertEquals(listOf("Topic 1"), app.repository.titles())
            assertEquals(2, guideRequests)
            assertEquals(
                guide,
                cache.parts
                    .getValue(LaunchPart.Guide)
                    .body
                    .decodeToString(),
            )
        }
}
