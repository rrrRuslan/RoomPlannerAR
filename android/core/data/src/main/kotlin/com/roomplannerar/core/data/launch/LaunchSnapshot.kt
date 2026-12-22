package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart

/** Why a part is not fresh (design.md, section 2.1). */
enum class PartFailure { Offline, Server }

/**
 * State of one part in this process: [body] is the document (fresh or cached, null when missing), [fresh] means it was
 * received or confirmed (304) during this session. [failure] explains the last failed attempt for a non-fresh part.
 */
class PartSlot(
    val body: ByteArray?,
    val etag: String?,
    val fresh: Boolean,
    val failure: PartFailure?,
)

/** All five parts after an attempt. Applied as one update, never part by part. */
class LaunchSnapshot(
    slots: Map<LaunchPart, PartSlot>,
) {
    /** An immutable copy: the loader keeps changing its own working map. */
    val slots: Map<LaunchPart, PartSlot> = slots.toMap()

    fun body(part: LaunchPart): ByteArray? = slots[part]?.body

    fun isFresh(part: LaunchPart): Boolean = slots[part]?.fresh == true

    /** The catalog exists when both `menu` and `models` exist (fresh or cached); `tags` only adds the filter. */
    val catalogAvailable: Boolean
        get() = body(LaunchPart.Menu) != null && body(LaunchPart.Models) != null

    /** `Offline` wins when the missing catalog parts have different reasons (design.md, decision A13). */
    fun catalogFailure(): PartFailure? {
        val missing = listOf(LaunchPart.Menu, LaunchPart.Models).filter { body(it) == null }
        if (missing.isEmpty()) return null
        return if (missing.any {
                slots[it]?.failure == PartFailure.Offline
            }
        ) {
            PartFailure.Offline
        } else {
            PartFailure.Server
        }
    }

    /**
     * Row 6 of the launch table (design.md): no catalog and the missing `menu`/`models` failed only with `server`.
     * The launch shows the error screen, without automatic retry. The one place that decides it.
     */
    val isServerErrorWithoutCatalog: Boolean
        get() = !catalogAvailable && catalogFailure() != PartFailure.Offline

    /** Some part that is not fresh failed because there was no connection. */
    val hasOfflineFailure: Boolean
        get() = slots.values.any { !it.fresh && it.failure == PartFailure.Offline }

    val clientConfig: ByteArray? get() = body(LaunchPart.ClientConfig)
}
