package com.roomplannerar.core.data.consent

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FileConsentStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file() = File(folder.root, "consent/decision")

    @Test
    fun analytics_consentBeforeDataCollection_noSavedDecisionIsUnanswered() {
        assertEquals(ConsentRecord(ConsentDecision.Unanswered), FileConsentStore(file()).read())
    }

    @Test
    fun analytics_consentBeforeDataCollection_theThreeStatesAndTheCleanupMarkAreKept() {
        val records =
            listOf(
                ConsentRecord(ConsentDecision.Granted),
                ConsentRecord(ConsentDecision.Denied),
                ConsentRecord(ConsentDecision.Denied, cleanupPending = true),
                ConsentRecord(ConsentDecision.Granted, cleanupPending = true),
            )
        records.forEach {
            assertTrue(FileConsentStore(file()).write(it))
            assertEquals(it, FileConsentStore(file()).read())
        }
    }

    @Test
    fun analytics_consentBeforeDataCollection_anUnreadableDecisionIsUnanswered() {
        file().mkdirs() // a directory in place of the file: it cannot be read
        assertEquals(ConsentRecord(), FileConsentStore(file()).read())
        file().delete()
        listOf("", "yes", "Granted", "\u0000\u0001").forEach {
            file().writeText(it)
            assertEquals("\"$it\"", ConsentRecord(), FileConsentStore(file()).read())
        }
    }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStored() {
        val store = FileConsentStore(file())
        assertTrue(store.write(ConsentRecord(ConsentDecision.Granted)))
        File(file().parentFile, "decision.tmp").mkdirs() // the new record cannot be written
        assertFalse(store.write(ConsentRecord(ConsentDecision.Denied)))
        assertEquals(ConsentRecord(ConsentDecision.Granted), store.read())
    }

    /** `noBackupFilesDir` is left out of the cloud backup and of the transfer to another device by the system. */
    @Test
    fun analytics_consentBeforeDataCollection_theDecisionIsNeitherBackedUpNorTransferred() {
        val context = RuntimeEnvironment.getApplication()
        val path = ConsentModule.consentFile(context).absolutePath
        assertTrue(path, path.startsWith(context.noBackupFilesDir.absolutePath))
    }
}
