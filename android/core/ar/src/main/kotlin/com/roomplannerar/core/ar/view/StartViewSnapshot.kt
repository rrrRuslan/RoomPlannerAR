package com.roomplannerar.core.ar.view

import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.Image
import android.view.Surface
import android.view.View
import io.github.sceneview.ar.arcore.toArgbBitmap
import java.io.ByteArrayOutputStream

/** In memory only: never write it to a file, a log or a report. */
internal fun Image.toJpeg(rotationDegrees: Int): ByteArray? {
    val bitmap = toArgbBitmap(rotationDegrees) ?: return null
    val jpeg = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpeg)
    bitmap.recycle()
    return jpeg.toByteArray()
}

/** How to turn the image of the camera [cameraId] clockwise to see it upright in [view]. */
internal fun imageRotation(
    view: View,
    cameraId: String,
): Int {
    val sensor =
        view.context
            .getSystemService(CameraManager::class.java)
            .getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.SENSOR_ORIENTATION)
    return imageRotation(sensor ?: USUAL_SENSOR_ORIENTATION, view.display?.rotation ?: Surface.ROTATION_0)
}

/** [displayRotation] is a `Surface.ROTATION_*` constant: quarter turns. */
internal fun imageRotation(
    sensorOrientation: Int,
    displayRotation: Int,
): Int = (sensorOrientation - displayRotation * QUARTER_TURN + FULL_TURN) % FULL_TURN

private const val JPEG_QUALITY = 85
private const val USUAL_SENSOR_ORIENTATION = 90
private const val QUARTER_TURN = 90
private const val FULL_TURN = 360
