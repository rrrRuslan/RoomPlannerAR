package com.roomplannerar.feature.arsession.editor

import com.roomplannerar.core.data.flags.LocalFlag
import kotlinx.coroutines.Dispatchers

class MemoryFlag(
    private val writable: Boolean = true,
) : LocalFlag {
    private var value = false

    override fun isSet() = value

    override fun set(value: Boolean) {
        if (writable) this.value = value
    }
}

fun tipsStore(
    basics: LocalFlag = MemoryFlag(),
    editing: LocalFlag = MemoryFlag(),
) = EditorTipsStore(basics, editing, Dispatchers.Unconfined)
