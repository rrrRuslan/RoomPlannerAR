package com.roomplannerar.core.data.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaterRuleTest {
    private val recommended = AppVersion(2, 1, 0)
    private val hour = 60L * 60 * 1000
    private val record = LaterRecord("2.1.0", 1_000_000L)

    @Test
    fun appLaunch_softUpdateCanBePostponed_postponedDialogIsNotRepeatedOnNextLaunches() {
        assertTrue(LaterRule.isPostponed(record, recommended, record.atMillis))
        assertTrue(LaterRule.isPostponed(record, recommended, record.atMillis + 167 * hour))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_dialogReturnsAfterSevenDays() {
        assertFalse(LaterRule.isPostponed(record, recommended, record.atMillis + 168 * hour))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_newRecommendedVersionShowsTheDialogAgain() {
        assertFalse(LaterRule.isPostponed(record, AppVersion(2, 2, 0), record.atMillis + hour))
        assertFalse(LaterRule.isPostponed(record, AppVersion(2, 0, 0), record.atMillis + hour))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_clockMovedBackOrNoRecordShowsTheDialog() {
        assertFalse(LaterRule.isPostponed(record, recommended, record.atMillis - 1))
        assertFalse(LaterRule.isPostponed(null, recommended, record.atMillis))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_failedWriteIsSwallowed() {
        val blocker = java.io.File.createTempFile("later", "blocker")
        try {
            // The parent is a regular file, so the directory cannot be created and writing fails.
            val store = FileUpdateLaterStore(java.io.File(blocker, "later.txt"))
            store.write(LaterRecord("1.2.0", 5L))
            assertEquals(null, store.read())
        } finally {
            blocker.delete()
        }
    }
}
