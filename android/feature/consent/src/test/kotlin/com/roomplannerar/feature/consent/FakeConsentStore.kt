package com.roomplannerar.feature.consent

import com.roomplannerar.core.data.consent.ConsentRecord
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.consent.ConsentStore
import com.roomplannerar.core.data.consent.NoDataCollection
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

internal class FakeConsentStore(
    var record: ConsentRecord = ConsentRecord(),
) : ConsentStore {
    var fails = false

    override fun read() = record

    override fun write(record: ConsentRecord): Boolean {
        if (!fails) this.record = record
        return !fails
    }
}

/** The real repository; the write waits until the test lets the scheduler run. */
internal fun TestScope.consentRepository(store: ConsentStore) =
    ConsentRepository(store, NoDataCollection, StandardTestDispatcher(testScheduler), this)
