package com.roomplannerar.core.data.consent

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConsentRepositoryTest {
    private val calls = mutableListOf<String>()
    private var cleanupDone: (() -> Unit)? = null

    private val collection =
        object : DataCollection {
            override fun onProcessStart(
                consent: ConsentRecord,
                cleanupDone: () -> Unit,
            ) {
                calls += "process ${consent.decision} ${consent.cleanupPending}"
                this@ConsentRepositoryTest.cleanupDone = cleanupDone
            }

            override fun start(consent: ConsentRecord) {
                calls += "start ${consent.cleanupPending}"
            }

            override fun suspendIntake() {
                calls += "suspend"
            }

            override fun resumeIntake() {
                calls += "resume"
            }

            override fun stopAndDelete() {
                calls += "delete"
            }
        }

    private class Store(
        var record: ConsentRecord = ConsentRecord(),
    ) : ConsentStore {
        var fails = false

        override fun read() = record

        override fun write(record: ConsentRecord): Boolean {
            if (!fails) this.record = record
            return !fails
        }
    }

    private fun TestScope.repository(store: Store) =
        ConsentRepository(store, collection, StandardTestDispatcher(testScheduler), this)

    @Test
    fun analytics_consentBeforeDataCollection_userGrantsConsentOnFirstLaunch() =
        runTest {
            val store = Store()
            assertTrue(repository(store).decide(granted = true))
            assertEquals(ConsentRecord(ConsentDecision.Granted), store.record)
            assertEquals(listOf("start false"), calls)
        }

    @Test
    fun analytics_consentBeforeDataCollection_userDeclinesConsent() =
        runTest {
            val store = Store()
            val repository = repository(store)
            assertTrue(repository.decide(granted = false))
            // Nothing was ever started, so there is nothing to delete.
            assertEquals(ConsentRecord(ConsentDecision.Denied), store.record)
            assertEquals(ConsentDecision.Denied, repository.current().decision)
            assertEquals(emptyList<String>(), calls)
        }

    @Test
    fun analytics_consentBeforeDataCollection_answerCannotBeStored() =
        runTest {
            val store = Store().apply { fails = true }
            val repository = repository(store)
            assertFalse(repository.decide(granted = true))
            assertEquals(ConsentDecision.Unanswered, repository.current().decision)
            assertEquals(emptyList<String>(), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_userRevokesConsent() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Granted))
            assertTrue(repository(store).decide(granted = false))
            assertEquals(ConsentRecord(ConsentDecision.Denied, cleanupPending = true), store.record)
            assertEquals(listOf("suspend", "delete"), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_consentSettingCannotBeStored() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Granted)).apply { fails = true }
            val repository = repository(store)
            assertFalse(repository.decide(granted = false))
            assertEquals(ConsentDecision.Granted, repository.current().decision)
            assertEquals(listOf("suspend", "resume"), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_userGrantsConsentAfterDeclining() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Denied))
            assertTrue(repository(store).decide(granted = true))
            assertEquals(listOf("start false"), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_theCleanupMarkStaysUntilNothingIsLeft() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Denied, cleanupPending = true))
            val repository = repository(store)
            repository.onProcessStart()
            repository.decide(granted = true)
            assertEquals(listOf("process Denied true", "start true"), calls)
            assertTrue(store.record.cleanupPending)

            cleanupDone!!()
            advanceUntilIdle()

            assertEquals(ConsentRecord(ConsentDecision.Granted), store.record)
            assertEquals(ConsentRecord(ConsentDecision.Granted), repository.current())
        }

    @Test
    fun analytics_consentCanBeChangedLater_leavingTheScreenDoesNotStopAWithdrawal() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Granted))
            val repository = repository(store)
            val screen = launch { repository.decide(granted = false) }
            runCurrent()
            screen.cancelAndJoin()
            advanceUntilIdle()
            assertEquals(ConsentDecision.Denied, store.record.decision)
            assertEquals(listOf("suspend", "delete"), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_aLateCleanupKeepsTheMarkOfANewerWithdrawal() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Denied, cleanupPending = true))
            val repository = repository(store)
            repository.onProcessStart()
            repository.decide(granted = true)
            repository.decide(granted = false)

            cleanupDone!!()
            advanceUntilIdle()

            val withdrawn = ConsentRecord(ConsentDecision.Denied, cleanupPending = true)
            assertEquals(withdrawn, store.record)
            assertEquals(withdrawn, repository.current())
            assertEquals(listOf("process Denied true", "start true", "suspend", "delete"), calls)
        }

    @Test
    fun analytics_consentCanBeChangedLater_aCleanupThatCannotBeSavedKeepsTheMark() =
        runTest {
            val store = Store(ConsentRecord(ConsentDecision.Denied, cleanupPending = true))
            val repository = repository(store)
            repository.onProcessStart()
            store.fails = true
            cleanupDone!!()
            advanceUntilIdle()
            assertTrue(repository.current().cleanupPending)
            store.fails = false
            repository.decide(granted = true)
            assertEquals(ConsentRecord(ConsentDecision.Granted, cleanupPending = true), store.record)
        }
}
