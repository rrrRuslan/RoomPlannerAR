package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.FakeRoomScan
import com.roomplannerar.core.ar.scan.HeightProblem
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.MarkProblem
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.ar.scan.RoomScan
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.RoomScanState.Scanning
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanOpening
import com.roomplannerar.core.ar.scan.ScanPhone
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.scan.WallHeight
import com.roomplannerar.core.ar.session.ArSessionError
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoomScanHandlerTest {
    private val opened = mutableListOf<Pair<LengthUnits, FakeRoomScan>>()
    private val sent = mutableListOf<Map<*, *>>()
    private val handler = handler { units -> FakeRoomScan().also { opened += units to it } }

    @Test
    fun roomScan_guidedCornerCapture_everyStateReachesDart() {
        val walls = listOf(4.0, 3.0, 5.0)
        val outline = Scanning(ScanStep.Outline, cornerCount = 3, wallLengthsMeters = walls)
        val door = ScanOpening("door", 0, OpeningType.DOOR, 1.5, 0.9, 2.1)
        val window = ScanOpening("window", 2, OpeningType.WINDOW, 2.0, 1.2, 1.4, 0.9)

        fun corners(
            reticle: CornerReticle,
            count: Int,
            hint: ScanHint = ScanHint.NONE,
        ) = Scanning(ScanStep.Corners(reticle), hint, count, walls.take(maxOf(count - 1, 0)))
        val states =
            mapOf(
                "lookingForTheFloor" to corners(CornerReticle.NO_FLOOR, 0, ScanHint.MOVE_SLOWLY),
                "twoCorners" to corners(CornerReticle.READY, 2),
                "aboveTheFloor" to corners(CornerReticle.OFF_FLOOR, 2),
                "atTheFirstCorner" to corners(CornerReticle.CLOSES_OUTLINE, 3),
                "outline" to outline.copy(openings = listOf(door)),
                "emptyHeight" to outline.copy(wallHeight = WallHeight(null, HeightProblem.OUT_OF_RANGE)),
                "heightUnderADoor" to outline.copy(wallHeight = WallHeight(2.0, HeightProblem.LOWER_THAN_OPENING)),
                "markingAPassage" to
                    outline.copy(step = ScanStep.MarkingOpening(OpeningType.OPENING, isFirstCornerMarked = true)),
                "sheetOfAWindow" to outline.copy(step = ScanStep.EditingOpening(window, isNew = true)),
            )

        assertEquals(fixture("guided_scan_states").plain(), states.mapValues { it.value.toWire() }.plain())
    }

    @Test
    fun roomScan_scanSessionStartStates_everyStateReachesDart() {
        val examples = fixture("room_scan_states")
        val states =
            mapOf(
                "starting" to RoomScanState.Starting,
                "cameraUnavailable" to RoomScanState.Failed(ArSessionError.CAMERA_UNAVAILABLE),
                "cameraPermissionDenied" to RoomScanState.Failed(ArSessionError.CAMERA_PERMISSION_DENIED),
                "notSupported" to RoomScanState.Failed(ArSessionError.AR_NOT_AVAILABLE),
                "ready" to RoomScanState.Tips,
                "interrupted" to RoomScanState.Interrupted,
                "processingFailed" to RoomScanState.ProcessingFailed,
            )
        states.forEach { (name, state) -> assertEquals(name, examples.get(name).plain(), state.toWire().plain()) }
        listOf(ArSessionError.RUNTIME_FAILED, ArSessionError.UNKNOWN).forEach {
            assertEquals("unknown", RoomScanState.Failed(it).toWire()["error"])
        }
    }

    @Test
    fun roomScan_scanningGuidanceHints_sameNamesAsOnIos() {
        val names = ScanHint.entries.map { Scanning(hint = it).toWire()["hint"] }
        assertEquals(listOf(null, "lowLight", "fastMotion", "lowTexture", "tooClose", "recoveringTracking"), names)
    }

    @Test
    fun roomScan_guidedCornerCapture_everyRefusalIsKnownInDart() {
        call("openScan")
        val scan = opened.single().second
        val marks =
            MarkProblem.entries.map {
                scan.markProblem = it
                call("scanMark")
            }
        val saves =
            OpeningProblem.entries.map {
                scan.openingProblem = it
                call("scanSaveOpening", SIZES)
            }

        val expected = fixture("guided_scan_problems")
        assertEquals(expected.getJSONArray("scanMark").plain(), marks)
        assertEquals(expected.getJSONArray("scanSaveOpening").plain(), saves)
    }

    @Test
    fun roomScan_guidedCornerCapture_commandsReachTheScan() {
        val commands =
            listOf(
                "startScan" to null,
                "scanMark" to null,
                "scanUndo" to null,
                "scanSetWallHeight" to 2.7,
                "scanAddOpening" to "window",
                "scanCancelOpening" to null,
                "scanSaveOpening" to SIZES,
                "scanDeleteOpening" to "id",
                "finishScan" to null,
            )
        commands.forEach { (method, arguments) -> assertNull(call(method, arguments)) }

        call("openScan", mapOf("withTips" to true, "units" to "imperial"))
        val (units, scan) = opened.single()
        scan.emit(RoomScanState.Tips)
        scan.removedOpenings = 2
        commands.forEach { (method, arguments) ->
            assertEquals(if (method == "scanUndo") 2 else null, call(method, arguments))
        }

        assertEquals(LengthUnits.IMPERIAL, units)
        assertEquals(LengthUnits.IMPERIAL, handler.labels.value.units)
        assertEquals(2.7, scan.wallHeightMeters!!, 0.0)
        assertEquals(
            listOf("start", "mark", "undo", "setWallHeight", "addOpening") +
                listOf("cancelOpening", "saveOpening", "deleteOpening", "finish"),
            scan.commands,
        )
        call("scanSetWallHeight", null)
        assertNull(scan.wallHeightMeters)
        call("scanAddOpening", "gate")
        call("scanEditOpening", 5)
        assertEquals("setWallHeight", scan.commands.last())
    }

    @Test
    fun roomScan_restartScan_sameScanWithoutTips() {
        call("openScan")
        val scan = opened.single().second
        scan.emit(RoomScanState.Failed(ArSessionError.CAMERA_UNAVAILABLE))
        call("openScan", mapOf("withTips" to true))
        listOf(RoomScanState.Interrupted, RoomScanState.ProcessingFailed).forEach {
            scan.emit(it)
            call("openScan", mapOf("withTips" to false))
        }

        assertEquals(listOf("retry", "restart", "restart"), scan.commands)
        assertEquals(1, opened.size)
    }

    @Test
    fun roomScan_cancelScanning_nextScanIsNew() {
        call("openScan")
        call("closeScan")
        assertTrue(opened.single().second.isClosed)
        assertNull(handler.scan.value)

        call("openScan")
        call("openScan", mapOf("withTips" to true))
        assertEquals(listOf(true, true, false), opened.map { it.second.isClosed })
        sent.clear()
        opened[1].second.emit(RoomScanState.Tips)
        assertTrue(sent.isEmpty())
        opened[2].second.emit(RoomScanState.Tips)
        assertEquals(listOf(mapOf("scan" to "ready")), sent)
    }

    @Test
    fun roomScan_startANewScan_methodsOfTheSessionAreNotTaken() {
        assertFalse(handler.handle("scan", null, mockk()))
    }

    /** The same file is played by `GuidedScanScenarioTest` in the native app and read by `room_model_test.dart`. */
    @Test
    fun roomScan_guidedCornerCapture_samePointsGiveTheModelOfTheNativeApp() {
        val scenario = JSONObject(File(SCENARIO).readText())
        val phone = ScanPhone()
        val handler = handler { phone.scan }
        handler.call("openScan")
        val steps = scenario.getJSONArray("steps")
        repeat(steps.length()) { handler.play(steps.getJSONObject(it), phone) }

        assertEquals("completed", sent.last()["scan"])
        val written = JSONObject(String(sent.last()["model"] as ByteArray))
        assertEquals("$written", scenario.getJSONObject("model").plain(), written.plain())
    }

    private fun RoomScanHandler.play(
        step: JSONObject,
        phone: ScanPhone,
    ) {
        when (val name = step.getString("do")) {
            "start" -> {
                phone.look(0.0, 0.0)
                call("startScan")
            }

            "mark" -> {
                val at = step.getJSONArray("at")
                phone.look(at.getDouble(0), at.getDouble(1), step.optDouble("height", 0.0))
                assertNull("$step", call("scanMark"))
            }

            "undo" -> {
                assertEquals(0, call("scanUndo"))
            }

            "setWallHeight" -> {
                call("scanSetWallHeight", step.getDouble("meters"))
            }

            "addOpening" -> {
                call("scanAddOpening", step.getString("type"))
            }

            "saveOpening" -> {
                val sizes = listOf("width", "height", "sillHeight").associateWith { step.optDouble(it, 0.0) }
                assertNull("$step", call("scanSaveOpening", sizes))
            }

            "finish" -> {
                call("finishScan")
            }

            else -> {
                error("Unknown step $name")
            }
        }
    }

    private fun handler(scans: (LengthUnits) -> RoomScan): RoomScanHandler {
        val events = mockk<EventChannel.EventSink>()
        every { events.success(any()) } answers { sent += firstArg<Map<*, *>>() }
        return RoomScanHandler({ scans(it) }, CoroutineScope(Dispatchers.Unconfined)).also { it.onListen(null, events) }
    }

    private fun call(
        method: String,
        arguments: Any? = null,
    ) = handler.call(method, arguments)

    private fun RoomScanHandler.call(
        method: String,
        arguments: Any? = null,
    ): Any? {
        val answers = mutableListOf<Any?>()
        val result = mockk<MethodChannel.Result>()
        every { result.success(any()) } answers { answers += firstArg<Any?>() }
        assertTrue(method, handle(method, arguments, result))
        verify(exactly = 1) { result.success(any()) }
        return answers.single()
    }

    private fun fixture(name: String) = JSONObject(File("../test/fixtures/$name.json").readText())

    /** To compare JSON with what goes to Dart: numbers to 1e-6. */
    private fun Any?.plain(): Any? =
        when (this) {
            is JSONObject -> keys().asSequence().associateWith { get(it).plain() }
            is JSONArray -> List(length()) { get(it).plain() }
            is Map<*, *> -> mapValues { it.value.plain() }
            is List<*> -> map { it.plain() }
            is Number -> Math.round(toDouble() * 1e6)
            JSONObject.NULL -> null
            else -> this
        }

    private companion object {
        const val SCENARIO = "../../../../android/core/ar/src/test/resources/guided_scan.json"
        val SIZES = mapOf("width" to 1.2, "height" to 1.4, "sillHeight" to 0.9)
    }
}
