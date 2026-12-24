package com.roomplannerar.feature.arentry

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.pm.PackageManager
import com.roomplannerar.core.data.flags.LocalFlag
import javax.inject.Inject

/** What the platform reports right now; read before every action, never cached. */
data class CameraFacts(
    val granted: Boolean,
    /** `shouldShowRequestPermissionRationale`: denied before, and the system will ask again. */
    val rationale: Boolean,
    val blockedByPolicy: Boolean,
)

enum class CameraStatus { Granted, Requestable, NeedsSettings, BlockedByPolicy }

private const val UNASKED_MILLIS = 500L

/**
 * Android does not tell "never asked" from "don't ask again": both have no rationale. So a denial seen once (the
 * rationale) is remembered until the access is granted. A closed request leaves no rationale and no mark.
 *
 * The mark can be wrong after Settings ("Ask every time" looks like "don't ask again"), and a denial made in Settings
 * leaves none. So the mark is dropped on the way to Settings, and set again when a request is refused unasked.
 *
 * How fast a refusal comes depends on the phone. So the second one in a row without a rationale also leads to Settings,
 * but leaves no mark: the user may have closed the request both times.
 */
class CameraPermission
    @Inject
    constructor(
        @CameraDenied private val denied: LocalFlag,
        @CameraRefused private val refused: LocalFlag,
    ) {
        fun status(facts: CameraFacts): CameraStatus =
            when {
                facts.blockedByPolicy -> {
                    CameraStatus.BlockedByPolicy
                }

                facts.granted -> {
                    denied.set(false)
                    refused.set(false)
                    CameraStatus.Granted
                }

                facts.rationale -> {
                    denied.set(true)
                    refused.set(false)
                    CameraStatus.Requestable
                }

                denied.isSet() -> {
                    CameraStatus.NeedsSettings
                }

                else -> {
                    CameraStatus.Requestable
                }
            }

        /** The user goes to Settings and may change the mode there, which cannot be read back. */
        fun forgetDenial() {
            denied.set(false)
            refused.set(false)
        }

        /** After a request that ended without the access: true when only Settings can help now. */
        fun onlySettingsHelp(
            facts: CameraFacts,
            answerMillis: Long,
        ): Boolean =
            when {
                facts.rationale -> {
                    false
                }

                // The system answered without showing its request: Android does not say so, but no person is this
                // fast.
                answerMillis < UNASKED_MILLIS -> {
                    denied.set(true)
                    true
                }

                else -> {
                    refused.isSet().also { refused.set(true) }
                }
            }
    }

/** Reads [CameraFacts] of this moment. */
fun Activity.cameraFacts(): CameraFacts {
    val permission = Manifest.permission.CAMERA
    val policy = getSystemService(DevicePolicyManager::class.java)
    return CameraFacts(
        granted = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED,
        rationale = shouldShowRequestPermissionRationale(permission),
        blockedByPolicy =
            policy?.getCameraDisabled(null) == true ||
                packageManager.isPermissionRevokedByPolicy(permission, packageName),
    )
}
