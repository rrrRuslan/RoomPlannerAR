package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import kotlin.math.sqrt

/**
 * A phone with a synthetic floor 1.4 m below the start of the AR session, as the AR view gives it to [scan]. Also in the
 * tests of `ar_bridge`; no JUnit here: the device tests have none.
 */
internal class ScanPhone(
    units: LengthUnits = LengthUnits.METRIC,
) {
    private var lastId = 0
    val scan = RoomScanModel(units) { "00000000-0000-4000-8000-%012d".format(++lastId) }
    val scanning get() = scan.state.value as RoomScanState.Scanning

    var time = 0L
    var position = Vector3(1.0, 0.0, 1.0)
    var surfaces = listOf(UpwardSurface(FLOOR, 4.0))

    fun start() =
        apply {
            look(0.0, 0.0)
            scan.start()
        }

    /** One camera image; the images are so rare that the reticle does not smooth anything. */
    fun look(
        x: Double,
        z: Double,
        height: Double = 0.0,
        tracking: ArTracking = ArTracking.NORMAL,
        afterMillis: Long = 400,
    ) {
        time += afterMillis
        val offset = Vector3(x, FLOOR + height, z) - position
        val forward = offset * (1 / sqrt(offset.dot(offset)))
        scan.onFrame(time, CameraPose(position, forward, Vector3(0.0, 1.0, 0.0)), tracking) { surfaces }
    }

    fun mark(
        x: Double,
        z: Double,
        height: Double = 0.0,
    ): MarkProblem? {
        look(x, z, height)
        return scan.mark()
    }

    fun markAll(vararg corners: Pair<Double, Double>) = corners.forEach { (x, z) -> expectMarked(x, z) }

    /** 4 x 3 m: the walls are z = 0, x = 4, z = 3 and x = 0. */
    fun closeRoom() =
        apply {
            markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0, 0.0 to 3.0, 0.1 to 0.05)
            check(scanning.step == ScanStep.Outline) { scanning }
        }

    /** On the wall z = 0, from [left] to [right]; stops at the sheet. */
    fun measure(
        type: OpeningType,
        left: Double,
        right: Double,
        bottom: Double,
        top: Double,
    ): ScanOpening {
        scan.addOpening(type)
        expectMarked(left, 0.0, bottom)
        expectMarked(right, 0.0, top)
        return (scanning.step as ScanStep.EditingOpening).opening
    }

    private fun expectMarked(
        x: Double,
        z: Double,
        height: Double = 0.0,
    ) {
        val problem = mark(x, z, height)
        check(problem == null) { "$x, $z: $problem" }
    }

    fun save(opening: ScanOpening) =
        scan.saveOpening(opening.widthMeters, opening.heightMeters, opening.sillHeightMeters)

    companion object {
        const val FLOOR = -1.4
    }
}

internal fun FloorPoint.rounded() = FloorPoint(Math.round(x * 1e6) / 1e6, Math.round(z * 1e6) / 1e6)
