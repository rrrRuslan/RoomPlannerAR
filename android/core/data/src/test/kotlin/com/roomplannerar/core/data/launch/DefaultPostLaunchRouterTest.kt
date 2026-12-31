package com.roomplannerar.core.data.launch

import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.consent.FileConsentStore
import com.roomplannerar.core.data.consent.NoDataCollection
import com.roomplannerar.core.data.flags.FileFlag
import com.roomplannerar.core.data.launch.PostLaunchTarget.Consent
import com.roomplannerar.core.data.launch.PostLaunchTarget.Home
import com.roomplannerar.core.data.launch.PostLaunchTarget.Onboarding
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The router over the real files; each call of [route] is a new process. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultPostLaunchRouterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val consentFile by lazy { File(folder.root, "consent") }
    private val completedFile by lazy { File(folder.root, "completed") }

    private fun TestScope.consent() =
        ConsentRepository(
            FileConsentStore(consentFile),
            NoDataCollection,
            StandardTestDispatcher(testScheduler),
            this,
        )

    private suspend fun TestScope.route() =
        DefaultPostLaunchRouter(consent(), FileFlag(completedFile), StandardTestDispatcher(testScheduler)).route()

    private fun complete() = FileFlag(completedFile).set(true)

    @Test
    fun appLaunch_launchRouting_firstLaunchRoutesToOnboarding() = runTest { assertEquals(Consent(Onboarding), route()) }

    @Test
    fun appLaunch_launchRouting_repeatLaunchRoutesToMain() =
        runTest {
            consent().decide(granted = false)
            complete()
            assertEquals(Home, route())
        }

    @Test
    fun appLaunch_launchRouting_consentIsAskedAlthoughOnboardingIsCompleted() =
        runTest {
            complete()
            assertEquals(Consent(Home), route())
            consentFile.writeText("something else") // cannot be read as a decision
            assertEquals(Consent(Home), route())
        }

    @Test
    fun appLaunch_launchRouting_interruptedOnboardingDoesNotAskForConsentAgain() =
        runTest {
            consent().decide(granted = true)
            assertEquals(Onboarding, route())
        }

    /** Nothing here has a connection to ask for: the request comes and the answer is kept on the device. */
    @Test
    fun analytics_consentBeforeDataCollection_consentAskedWhileOffline() =
        runTest {
            assertEquals(Consent(Onboarding), route())
            assertEquals(true, consent().decide(granted = true))
            assertEquals(Onboarding, route())
        }

    @Test
    fun appLaunch_onboardingIsShownUntilCompleted_onboardingInterrupted() =
        runTest {
            consent().decide(granted = true)
            // Closed in the middle of onboarding: nothing marks it, whatever step it was on.
            assertEquals(Onboarding, route())
            assertEquals(Onboarding, route())
        }

    @Test
    fun analytics_consentBeforeDataCollection_appClosedBeforeAnswering() =
        runTest {
            assertEquals(Consent(Onboarding), route())
            assertEquals(Consent(Onboarding), route())
        }

    @Test
    fun appLaunch_onboardingIsShownUntilCompleted_onboardingCompleted() =
        runTest {
            consent().decide(granted = true)
            assertEquals(Onboarding, route())
            complete()
            assertEquals(Home, route())
        }

    @Test
    fun appLaunch_onboardingIsShownUntilCompleted_completionMarkCannotBeRead() =
        runTest {
            consent().decide(granted = true)
            completedFile.mkdirs() // not a file: the mark cannot be read
            assertEquals(Onboarding, route())
        }
}
