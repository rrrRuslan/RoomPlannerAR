package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModelJson
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Plays `guided_scan.json`, shared with the Flutter plugin; its "about" describes the format. Robolectric has the
 * org.json of Android.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GuidedScanScenarioTest {
    private val phone = ScanPhone()
    private val scan = phone.scan

    @Test
    fun roomScan_guidedCornerCapture_samePointsGiveTheSharedModel() {
        val scenario =
            JSONObject(checkNotNull(javaClass.getResource("/guided_scan.json")).readText())
        val steps = scenario.getJSONArray("steps")
        repeat(steps.length()) { play(steps.getJSONObject(it)) }

        val model = (scan.state.value as RoomScanState.Finished).model
        val written = JSONObject(String(RoomModelJson.write(model)))
        assertEquals("$written", scenario.getJSONObject("model").rounded(), written.rounded())
    }

    private fun play(step: JSONObject) {
        when (val name = step.getString("do")) {
            "start" -> phone.start()
            "mark" -> phone.markAt(step)
            "undo" -> scan.undo()
            "setWallHeight" -> scan.setWallHeight(step.getDouble("meters"))
            "addOpening" -> scan.addOpening(OpeningType.valueOf(step.getString("type").uppercase()))
            "saveOpening" -> assertNull(scan.saveOpening(step))
            "finish" -> scan.finish()
            else -> error("Unknown step $name")
        }
    }

    private fun ScanPhone.markAt(step: JSONObject) {
        val at = step.getJSONArray("at")
        assertNull("$step", mark(at.getDouble(0), at.getDouble(1), step.optDouble("height", 0.0)))
    }

    private fun RoomScan.saveOpening(step: JSONObject) =
        saveOpening(step.getDouble("width"), step.getDouble("height"), step.optDouble("sillHeight", 0.0))

    private fun Any.rounded(): Any =
        when (this) {
            is JSONObject -> keys().asSequence().associateWith { get(it).rounded() }
            is JSONArray -> List(length()) { get(it).rounded() }
            is Number -> Math.round(toDouble() * 1e6)
            else -> this
        }
}
