package com.roomplannerar.core.ar.capability

/**
 * What this device can do in AR (`device-support`, "On-device AR support detection"). One immutable value: read it
 * again before every entry into AR, never keep it between entries.
 *
 * The modes (designs, scans, occlusion) are derived here, so every client shows the same ones.
 */
data class DeviceCapabilityProfile(
    val arSupport: ArSupport,
    val arServices: ArServicesState = ArServicesState.UNKNOWN,
    val depth: DepthSupport = DepthSupport.UNKNOWN,
) {
    /** Placing models. Stays available while the AR services are missing: starting a design leads to their install. */
    val designsAvailable: Boolean get() = arSupport == ArSupport.SUPPORTED

    /**
     * Guided capture on every ARCore device, with or without Depth API. Automatic capture from depth is not offered:
     * it needs ADR-006 and its own OpenSpec change.
     */
    val scanMethods: Set<ScanMethod>
        get() = if (arSupport == ArSupport.SUPPORTED) setOf(ScanMethod.GUIDED_CORNERS) else emptySet()

    val scansAvailable: Boolean get() = scanMethods.isNotEmpty()

    /** Only with confirmed depth data: [DepthSupport.UNKNOWN] never enables occlusion. */
    val occlusionAvailable: Boolean
        get() = arSupport == ArSupport.SUPPORTED && depth == DepthSupport.SUPPORTED

    /** An AR session can be opened right now, without installing or updating the AR services. */
    val canStartSession: Boolean
        get() = arSupport == ArSupport.SUPPORTED && arServices == ArServicesState.READY
}

enum class ArSupport {
    SUPPORTED,

    /** Known on the device, also offline: show "device not supported" and never offer to install the services. */
    UNSUPPORTED,

    /** The platform cannot tell without a network: show the offline state with Retry, not "not supported". */
    UNDETERMINED_OFFLINE,

    /** The check ended without a result: check again on the next AR entry, then show the error state with Retry. */
    UNDETERMINED_ERROR,
}

/** State of Google Play Services for AR (ARCore). */
enum class ArServicesState {
    READY,
    NOT_INSTALLED,
    OUTDATED,

    /** [ArSupport] is not [ArSupport.SUPPORTED], so the services do not matter. */
    UNKNOWN,
}

/** Environment depth data, on Android the ARCore Depth API. */
enum class DepthSupport {
    SUPPORTED,
    UNSUPPORTED,

    /**
     * Not readable yet: ARCore answers only through a session, which needs the installed services and the camera
     * permission. Read the profile again after either of them changes.
     */
    UNKNOWN,
}

enum class ScanMethod {
    /** The user aims at the room corners (docs/PROJECT.md 11.1, variant A). */
    GUIDED_CORNERS,
}
