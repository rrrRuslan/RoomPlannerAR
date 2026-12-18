package com.roomplannerar.core.ar.availability

/**
 * Checks whether this device can run AR (`device-support`, "On-device AR support detection").
 * Callers re-check before every entry into AR and show a loading state while [check] suspends.
 *
 * Skeleton (KAN-55): no implementation yet. The ARCore implementation maps `ArCoreApk.Availability`:
 * `SUPPORTED_INSTALLED` -> [ArAvailability.SUPPORTED]; `SUPPORTED_NOT_INSTALLED`, `SUPPORTED_APK_TOO_OLD` ->
 * [ArAvailability.NEEDS_INSTALL]; `UNSUPPORTED_DEVICE_NOT_CAPABLE` -> [ArAvailability.UNSUPPORTED];
 * `UNKNOWN_*` (e.g. offline without ARCore services) -> [ArAvailability.UNKNOWN]. Physical device only.
 */
fun interface ArAvailabilityChecker {
    suspend fun check(): ArAvailability
}

enum class ArAvailability {
    /** AR is supported and the AR services are installed and up to date. */
    SUPPORTED,

    /** The device is supported, but the AR services must be installed or updated first. */
    NEEDS_INSTALL,

    /** The device cannot run AR. */
    UNSUPPORTED,

    /** Support could not be determined (e.g. offline without AR services); the caller offers Retry. */
    UNKNOWN,
    ;

    val canStartSession: Boolean get() = this == SUPPORTED
}
