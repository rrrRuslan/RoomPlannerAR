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

/**
 * Android does not tell "never asked" from "don't ask again": both have no rationale. So a denial seen once (the
 * rationale) is remembered until the access is granted. A closed request leaves no rationale and no mark.
 */
class CameraPermission
    @Inject
    constructor(
        @CameraDenied private val denied: LocalFlag,
    ) {
        fun status(facts: CameraFacts): CameraStatus =
            when {
                facts.blockedByPolicy -> {
                    CameraStatus.BlockedByPolicy
                }

                facts.granted -> {
                    denied.set(false)
                    CameraStatus.Granted
                }

                facts.rationale -> {
                    denied.set(true)
                    CameraStatus.Requestable
                }

                denied.isSet() -> {
                    CameraStatus.NeedsSettings
                }

                else -> {
                    CameraStatus.Requestable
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
