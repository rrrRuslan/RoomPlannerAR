package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchStepsTest {
    private val installed = AppVersion(1, 0, 0)

    private fun config(vararg fields: String) =
        """{"clients":{"androidNative":{${fields.joinToString(
            ",",
        )}}}}""".toByteArray()

    private fun slot(
        body: ByteArray?,
        fresh: Boolean = true,
        failure: PartFailure? = null,
    ) = PartSlot(body, null, fresh, failure)

    private fun snapshot(
        catalog: Boolean = true,
        catalogFresh: Boolean = true,
        catalogFailure: PartFailure? = null,
        clientConfig: ByteArray? = null,
        configFresh: Boolean = true,
    ): LaunchSnapshot {
        val slots = HashMap<LaunchPart, PartSlot>()
        LaunchPart.entries.forEach { slots[it] = slot(null, fresh = false, failure = catalogFailure) }
        if (catalog) {
            slots[LaunchPart.Menu] = slot(validBody(LaunchPart.Menu), catalogFresh)
            slots[LaunchPart.Models] = slot(validBody(LaunchPart.Models), catalogFresh)
        }
        if (clientConfig != null) slots[LaunchPart.ClientConfig] = slot(clientConfig, configFresh)
        return LaunchSnapshot(slots)
    }

    private fun inputs(
        snapshot: LaunchSnapshot?,
        splashDone: Boolean = true,
        attemptActive: Boolean = false,
        continued: Boolean = false,
        softHandled: Boolean = false,
        later: LaterRecord? = null,
        installedVersion: AppVersion? = installed,
    ) = LaunchInputs(splashDone, attemptActive, snapshot, continued, softHandled, installedVersion, later, 0L)

    private fun resolve(vararg args: LaunchInputs) = LaunchSteps.resolve(args.single())

    @Test
    fun appLaunch_launchLoadingState_splashFirstThenLoadingWhileTheAttemptRuns() {
        assertEquals(LaunchStep.Splash, resolve(inputs(null, splashDone = false)))
        assertEquals(LaunchStep.Loading, resolve(inputs(null, attemptActive = true)))
        // A snapshot exists: a running attempt is a refresh and does not hide a catalog that is there.
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(), attemptActive = true)))
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_cachedForcedUpdateStaysWhileABackgroundAttemptRuns() {
        val body = config(""""minVersion":"2.0.0"""")
        val cached = snapshot(catalogFresh = false, clientConfig = body, configFresh = false)
        assertEquals(LaunchStep.ForcedUpdate, resolve(inputs(cached, attemptActive = true)))
    }

    @Test
    fun appLaunch_launchLoadingState_retryOverTheErrorOrOfflineScreenShowsTheSpinner() {
        val error = snapshot(catalog = false, catalogFailure = PartFailure.Server)
        val offline = snapshot(catalog = false, catalogFailure = PartFailure.Offline)
        assertEquals(LaunchStep.Loading, resolve(inputs(error, attemptActive = true)))
        assertEquals(LaunchStep.Loading, resolve(inputs(offline, attemptActive = true)))
    }

    @Test
    fun appLaunch_launchLoadingState_noSpinnerAfterContinueWhileAnAttemptRuns() {
        val error = snapshot(catalog = false, catalogFailure = PartFailure.Server)
        assertEquals(LaunchStep.Proceed, resolve(inputs(error, attemptActive = true, continued = true)))
    }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_differentReasonsOfMenuAndModelsShowOffline() {
        val slots = HashMap<LaunchPart, PartSlot>()
        LaunchPart.entries.forEach { slots[it] = slot(null, fresh = false, failure = PartFailure.Server) }
        slots[LaunchPart.Models] = slot(null, fresh = false, failure = PartFailure.Offline) // decision A13
        assertEquals(LaunchStep.Offline, resolve(inputs(LaunchSnapshot(slots))))
        slots[LaunchPart.Models] = slot(null, fresh = false, failure = PartFailure.Server)
        slots[LaunchPart.Menu] = slot(null, fresh = false, failure = PartFailure.Offline)
        assertEquals(LaunchStep.Offline, resolve(inputs(LaunchSnapshot(slots))))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_noDialogAfterALiftedForcedUpdate() {
        val config = config(""""recommendedVersion":"3.0.0"""")
        val fresh = snapshot(clientConfig = config)
        assertEquals(LaunchStep.SoftUpdate(AppVersion(3, 0, 0)), resolve(inputs(fresh)))
        assertEquals(LaunchStep.Proceed, resolve(inputs(fresh, softHandled = true)))
    }

    @Test
    fun appLaunch_launchLoadingState_timeoutDuringTheFirstLaunchSplashGoesStraightToTheResult() {
        // The attempt ended while the splash played: no loading screen, the error screen right after the splash.
        val failed = snapshot(catalog = false, catalogFailure = PartFailure.Server)
        assertEquals(LaunchStep.Error, resolve(inputs(failed, splashDone = true, attemptActive = false)))
    }

    @Test
    fun appLaunch_launchRouting_freshCatalogProceeds() {
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = config(""""minVersion":"1.0.0"""")))))
    }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_serverErrorShowsErrorThenContinueProceeds() {
        val failed = snapshot(catalog = false, catalogFailure = PartFailure.Server)
        assertEquals(LaunchStep.Error, resolve(inputs(failed)))
        assertEquals(LaunchStep.Proceed, resolve(inputs(failed, continued = true)))
    }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_noNetworkShowsOffline() {
        val failed = snapshot(catalog = false, catalogFailure = PartFailure.Offline)
        assertEquals(LaunchStep.Offline, resolve(inputs(failed)))
    }

    @Test
    fun appLaunch_launchDataCache_cachedCatalogProceedsWithoutAnErrorScreen() {
        val cached = snapshot(catalogFresh = false, catalogFailure = PartFailure.Server)
        assertEquals(LaunchStep.Proceed, resolve(inputs(cached)))
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_versionBelowMinimumBlocksEvenFromCacheOffline() {
        val body = config(""""minVersion":"2.0.0"""")
        assertEquals(LaunchStep.ForcedUpdate, resolve(inputs(snapshot(clientConfig = body))))
        val cached = snapshot(catalogFresh = false, clientConfig = body, configFresh = false)
        assertEquals(LaunchStep.ForcedUpdate, resolve(inputs(cached)))
    }

    @Test
    fun appLaunch_launchRouting_forcedUpdateAppliesOnlyAfterContinueWhenTheCatalogIsUnavailable() {
        val failed =
            snapshot(
                catalog = false,
                catalogFailure = PartFailure.Server,
                clientConfig = config(""""minVersion":"2.0.0""""),
            )
        assertEquals(LaunchStep.Error, resolve(inputs(failed)))
        assertEquals(LaunchStep.ForcedUpdate, resolve(inputs(failed, continued = true)))
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_versionMeetsTheMinimumOrConfigurationIsUnusable() {
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = config(""""minVersion":"1.0.0"""")))))
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = config(""""minVersion":"oops"""")))))
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = "{\"clients\":{}}".toByteArray()))))
        assertEquals(
            LaunchStep.Proceed,
            resolve(inputs(snapshot(clientConfig = config(""""minVersion":"9.0.0"""")), installedVersion = null)),
        )
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_versionBelowRecommendedShowsTheDialogOnFreshConfiguration() {
        val body = config(""""recommendedVersion":"1.2.0"""")
        assertEquals(LaunchStep.SoftUpdate(AppVersion(1, 2, 0)), resolve(inputs(snapshot(clientConfig = body))))
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = body), softHandled = true)))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_noSoftUpdateOnCachedData() {
        val body = config(""""recommendedVersion":"1.2.0"""")
        val cached = snapshot(clientConfig = body, configFresh = false)
        assertEquals(LaunchStep.Proceed, resolve(inputs(cached)))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_postponedVersionIsNotShownAgain() {
        val body = config(""""recommendedVersion":"1.2.0"""")
        val later = LaterRecord("1.2.0", 0L)
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = body), later = later)))
    }

    @Test
    fun appLaunch_versionComparison_minimumHigherThanRecommendedIsForced() {
        val body = config(""""minVersion":"3.0.0"""", """"recommendedVersion":"2.0.0"""")
        assertEquals(LaunchStep.ForcedUpdate, resolve(inputs(snapshot(clientConfig = body))))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_freshCatalogWithCachedClientConfigShowsNoDialog() {
        val body = config(""""recommendedVersion":"1.2.0"""")
        assertEquals(LaunchStep.Proceed, resolve(inputs(snapshot(clientConfig = body, configFresh = false))))
    }
}
