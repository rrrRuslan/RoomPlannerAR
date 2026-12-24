package com.roomplannerar.core.ar.capability

import android.app.Activity
import com.google.ar.core.ArCoreApk.InstallStatus
import com.google.ar.core.exceptions.FatalException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArServicesInstallerTest {
    private val activity = mockk<Activity>()
    private var online = true
    private val answers = ArrayDeque<() -> InstallStatus>()
    private val requests = mutableListOf<Boolean>()
    private var returned = CompletableDeferred(Unit)
    private val logged = mutableListOf<Exception>()
    private val installer =
        ArCoreServicesInstaller(
            network = { online },
            request = { _, userRequested ->
                requests += userRequested
                answers.removeFirst()()
            },
            awaitReturn = { returned.await() },
            log = { _, error -> logged += error },
        )

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_servicesNotInstalledAndUserAccepts() =
        runTest {
            returned = CompletableDeferred()
            answers += listOf({ InstallStatus.INSTALL_REQUESTED }, { InstallStatus.INSTALLED })

            val install = async { installer.install(activity) }
            runCurrent()
            assertFalse(install.isCompleted)

            returned.complete(Unit)
            assertEquals(ArServicesInstallResult.READY, install.await())
            // The second call must not show the dialog again.
            assertEquals(listOf(true, false), requests)
        }

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_userDeclinesInstallation() =
        runTest {
            answers +=
                listOf(
                    { InstallStatus.INSTALL_REQUESTED },
                    { throw UnavailableUserDeclinedInstallationException() },
                    { InstallStatus.INSTALLED },
                )

            assertEquals(ArServicesInstallResult.DECLINED, installer.install(activity))
            assertTrue(logged.isEmpty())

            // A later try is a new request by the user.
            assertEquals(ArServicesInstallResult.READY, installer.install(activity))
            assertEquals(listOf(true, false, true), requests)
        }

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_installationFails() =
        runTest {
            answers += listOf({ InstallStatus.INSTALL_REQUESTED }, { throw FatalException() })

            assertEquals(ArServicesInstallResult.FAILED, installer.install(activity))
            assertEquals(1, logged.size)
        }

    @Test
    fun deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_updateNeededWhileOffline() =
        runTest {
            online = false
            assertEquals(ArServicesInstallResult.OFFLINE, installer.install(activity))
            assertTrue(requests.isEmpty())

            online = true
            answers += { InstallStatus.INSTALLED }
            assertEquals(ArServicesInstallResult.READY, installer.install(activity))
        }
}
