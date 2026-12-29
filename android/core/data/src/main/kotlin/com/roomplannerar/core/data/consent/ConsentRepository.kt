package com.roomplannerar.core.data.consent

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.launch.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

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

        @Volatile
        private var saved: ConsentRecord? = null

        /** The saved record; a few bytes, read once. */
        fun current(): ConsentRecord = saved ?: store.read().also { saved = it }

        fun onProcessStart() {
            val asked = withdrawals
            collection.onProcessStart(current()) { cleanupDone(asked) }
        }

        /**
         * Saves the answer and starts or stops the collection. False when it could not be saved. A screen that is
         * left in the middle does not cancel it: a saved withdrawal always deletes the data.
         */
        suspend fun decide(granted: Boolean): Boolean = scope.async(io) { writes.withLock { save(granted) } }.await()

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
                saved = after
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
                    if (asked == withdrawals && before.cleanupPending && store.write(after)) saved = after
                }
            }
        }
    }
