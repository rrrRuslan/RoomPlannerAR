package com.roomplannerar.core.data.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileUpdateLaterStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun appLaunch_softUpdateCanBePostponed_recordIsReadBack() {
        val store = FileUpdateLaterStore(File(folder.root, "later.txt"))
        store.write(LaterRecord("1.2.0", 5L))
        assertEquals(LaterRecord("1.2.0", 5L), store.read())
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_failedWriteIsSwallowed() {
        val blocker = folder.newFile("blocker")
        // The parent is a regular file, so the directory cannot be created and writing fails.
        val store = FileUpdateLaterStore(File(blocker, "later.txt"))
        store.write(LaterRecord("1.2.0", 5L))
        assertNull(store.read())
    }
}
