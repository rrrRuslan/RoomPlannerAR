package com.roomplannerar.core.ar.setup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Plays the scenarios of `scene_setup.json`, shared with iOS; its "about" describes the format. */
@RunWith(Parameterized::class)
class SceneSetupTest(
    @Suppress("unused") private val name: String,
    private val scenario: JsonObject,
) {
    private val setup = SceneSetup()
    private var time = 0L

    @Test
    fun scenario() {
        scenario.getValue("steps").jsonArray.map { it.jsonObject }.forEach { step ->
            when (step["do"]?.jsonPrimitive?.content) {
                "track" -> track(step)
                "loseTracking" -> repeat(step.frames()) { frame(null) }
                "scan" -> setup.scan()
                "skip" -> setup.skip()
                "confirm" -> setup.confirm()
                "restart" -> setup.restart()
                null -> verify(step.getValue("expect").jsonObject)
                else -> error("Unknown step $step")
            }
        }
    }

    private fun JsonObject.frames() = (getValue("seconds").jsonPrimitive.double * FRAMES_PER_SECOND).roundToInt()

    private fun frame(camera: CameraPose?) {
        time += MILLIS_PER_FRAME
        setup.onFrame(time, camera)
    }

    private fun track(step: JsonObject) {
        val position = step.getValue("position").vector()
        val targets = step.getValue("targets").jsonArray.map { it.vector() }
        val frames = step.frames()
        for (i in 1..frames) {
            val along = i.toDouble() / frames * (targets.size - 1)
            val start = min(along.toInt(), targets.size - 1)
            val end = min(start + 1, targets.size - 1)
            val target = targets[start] + (targets[end] - targets[start]) * (along - start)
            val forward = (target - position).normalized()
            val up = step["up"]?.vector() ?: (Vector3(0.0, 1.0, 0.0) - forward * forward.y).normalized()
            frame(CameraPose(position, forward, up))
        }
    }

    private fun verify(expected: JsonObject) {
        val state = setup.state.value
        assertEquals("$expected", expected.getValue("step").jsonPrimitive.content, state.stepName())
        expected.forEach { (key, value) ->
            when (key) {
                "step" -> {}

                "actionsEnabled" -> {
                    assertEquals(
                        value.jsonPrimitive.boolean,
                        (state as SceneSetupState.StartPosition).actionsEnabled,
                    )
                }

                "progressPercent" -> {
                    val actual = (state as SceneSetupState.Scanning).progressPercent
                    assertTrue("$expected, but $state", abs(value.jsonPrimitive.int - actual) <= 1)
                }

                "gridHint" -> {
                    assertEquals(
                        value.jsonPrimitive.content,
                        (state as SceneSetupState.Scanning).gridHint.wireName(),
                    )
                }

                "gridCenter" -> {
                    assertClose(value.vector(), grid().center)
                }

                "gridNormal" -> {
                    assertClose(value.vector(), grid().normal)
                }

                "covered" -> {
                    assertCells(value, covered = true)
                }

                "notCovered" -> {
                    assertCells(value, covered = false)
                }

                else -> {
                    error("Unknown expectation $key")
                }
            }
        }
        // The grid is drawn only while it is scanned.
        assertEquals(state is SceneSetupState.Scanning, setup.grid != null)
    }

    private fun grid() = checkNotNull(setup.grid)

    private fun assertCells(
        cells: JsonElement,
        covered: Boolean,
    ) = cells.jsonArray.map { it.jsonArray }.forEach { (column, row) ->
        assertEquals("$column $row", covered, grid().isCovered(column.jsonPrimitive.int, row.jsonPrimitive.int))
    }

    private fun assertClose(
        expected: Vector3,
        actual: Vector3,
    ) {
        val difference = expected - actual
        assertTrue("Expected $expected, but was $actual", difference.dot(difference) < 1e-12)
    }

    private fun SceneSetupState.stepName() =
        when (this) {
            is SceneSetupState.StartPosition -> "startPosition"
            SceneSetupState.Instruction -> "instruction"
            is SceneSetupState.Scanning -> "scanning"
            SceneSetupState.Completed -> "completed"
            SceneSetupState.ReadyForPlacement -> "readyForPlacement"
        }

    private fun GridHint.wireName() =
        when (this) {
            GridHint.NONE -> "none"
            GridHint.LOOK_AT_SCANNED_AREA -> "lookAtScannedArea"
            GridHint.OFFER_RESTART -> "offerRestart"
        }

    private fun JsonElement.vector(): Vector3 {
        val (x, y, z) = jsonArray.map { it.jsonPrimitive.double }
        return Vector3(x, y, z)
    }

    private fun Vector3.normalized() = this * (1 / sqrt(dot(this)))

    companion object {
        private const val FRAMES_PER_SECOND = 10
        private const val MILLIS_PER_FRAME = 1_000L / FRAMES_PER_SECOND

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun scenarios(): List<Array<Any>> {
            val json = checkNotNull(SceneSetupTest::class.java.getResource("/scene_setup.json")).readText()
            val scenarios: JsonArray =
                Json
                    .parseToJsonElement(json)
                    .jsonObject
                    .getValue("scenarios")
                    .jsonArray
            return scenarios.map { it.jsonObject }.map { arrayOf(it.getValue("name").jsonPrimitive.content, it) }
        }
    }
}
