package com.roomplannerar.core.data.consent

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.launch.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** The saved record, an answer that is being saved and a failed save that the user has not been told about. */
data class ConsentStatus(
    val record: ConsentRecord,
    /** The answer being saved: true for "granted"; null when nothing is being saved. */
    val saving: Boolean? = null,
    val failed: Boolean = false,
)

/**
 * The one consent to analytics and crash reports. It changes only when the new answer is saved: after a failed save
 * the previous one applies, and without a previous one collection stays off.
 */
@Singleton
class ConsentRepository
    @Inject
    constructor(
        private val store: ConsentStore,
        private val collection: DataCollection,
        @IoDispatcher private val io: CoroutineDispatcher,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val writes = Mutex()

        /** Saved withdrawals in this process; changed under [writes]. */
        private var withdrawals = 0

        /** A few bytes, read once. */
        private val state by lazy { MutableStateFlow(ConsentStatus(store.read())) }

        /** It outlives the screens: one that is opened during a save, or after it, learns how it ended. */
        val status: StateFlow<ConsentStatus> get() = state.asStateFlow()

        /** The saved record. */
        fun current(): ConsentRecord = state.value.record

        fun onProcessStart() {
            val asked = withdrawals
            collection.onProcessStart(current()) { cleanupDone(asked) }
        }

        /**
         * Saves the answer and starts or stops the collection. False when it could not be saved. A screen that is
         * left in the middle does not cancel it: a saved withdrawal always deletes the data.
         */
        suspend fun decide(granted: Boolean): Boolean {
            state.update { it.copy(saving = granted, failed = false) }
            return scope
                .async(io) {
                    writes.withLock {
                        save(granted).also { written -> state.update { it.copy(saving = null, failed = !written) } }
                    }
                }.await()
        }

        /** The user has been told that the answer was not saved. */
        fun failureShown() = state.update { it.copy(failed = false) }

        private fun save(granted: Boolean): Boolean {
            val before = current()
            val withdrawn = !granted && before.decision == ConsentDecision.Granted
            if (withdrawn) collection.suspendIntake()
            val after =
                ConsentRecord(
                    decision = if (granted) ConsentDecision.Granted else ConsentDecision.Denied,
                    cleanupPending = before.cleanupPending || withdrawn,
                )
            val written = store.write(after)
            if (written) {
                state.update { it.copy(record = after) }
                if (withdrawn) withdrawals++
            }
            when {
                !written -> if (withdrawn) collection.resumeIntake()
                granted -> collection.start(after)
                withdrawn -> collection.stopAndDelete()
            }
            return written
        }

        /**
         * The cleanup that was asked for after [asked] withdrawals is over. A withdrawal since then left data of its
         * own behind: its mark stays for the next cleanup.
         */
        private fun cleanupDone(asked: Int) {
            scope.launch(io) {
                writes.withLock {
                    val before = current()
                    val after = before.copy(cleanupPending = false)
                    if (asked == withdrawals && before.cleanupPending && store.write(after)) {
                        state.update { it.copy(record = after) }
                    }
                }
            }
        }
    }
