package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.placement.ArModel
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.ArPlacementModel
import com.roomplannerar.core.ar.placement.CameraView
import com.roomplannerar.core.ar.placement.ItemBox
import com.roomplannerar.core.ar.placement.ItemPose
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.SurfacePlane
import com.roomplannerar.core.ar.placement.cross
import com.roomplannerar.core.ar.placement.normalized
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.IEEErem
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The same planes and gestures give the same positions as on iOS: plays `test/fixtures/placement_scenarios.json`, like
 * `PlacementTests.swift`. The format is in its "about".
 */
class PlacementScenariosTest {
    @Test
    fun arPlacement_everySharedScenario() {
        val scenarios =
            JSONObject(File("../test/fixtures/placement_scenarios.json").readText())
                .getJSONArray("scenarios")
                .objects()
        assertTrue(scenarios.isNotEmpty())

        val failures =
            scenarios.mapNotNull { scenario ->
                runCatching { Player(scenario).play() }
                    .exceptionOrNull()
                    ?.let { "${scenario.getString("name")}: $it" }
            }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}

private class Player(
    private val scenario: JSONObject,
) {
    private val editor = ArPlacementModel()
    private val planes = scenario.getJSONArray("planes").objects().map(::plane)
    private val events = mutableListOf<String>()
    private var camera = camera(Vector3(0.0, 1.5, 0.0), Vector3(0.0, 0.0, -2.0))
    private var time = 0L

    fun play() {
        CoroutineScope(Dispatchers.Unconfined).launch {
            editor.events.collect { event -> event.toWire()?.let { events += it.getValue("type") as String } }
        }
        editor.onSession(isReady = true, isTracking = true)
        scenario.getJSONArray("steps").objects().forEach { step ->
            if (step.has("do")) play(step) else verify(step.getJSONObject("expect"))
        }
    }

    private fun play(step: JSONObject) {
        when (val name = step.getString("do")) {
            "look" -> {
                camera = camera(step.vector("position"), step.vector("target"))
                editor.onSession(isReady = true, isTracking = true)
                frames(step) { editor.onFrame(time, camera) { planes } }
            }

            "loseTracking" -> {
                editor.onSession(isReady = true, isTracking = false)
                frames(step) {}
            }

            "add" -> {
                val box = step.getJSONArray("box")
                val min = box.getJSONArray(0).vector()
                val max = box.getJSONArray(1).vector()
                editor.add(ArModel("2 model", File("model.glb"), surface(step)))
                editor.onLoaded(checkNotNull(editor.loading.value), ItemBox((min + max) * 0.5, (max - min) * 0.5))
            }

            "confirm" -> {
                editor.confirm()
            }

            "cancel" -> {
                editor.cancel()
            }

            "done" -> {
                editor.done()
            }

            "delete" -> {
                editor.delete()
            }

            "longPress" -> {
                editor.onLongPress(screen(step.getJSONArray("at")))
            }

            "drag" -> {
                val positions = step.getJSONArray("points")
                val points = positions.indices().map { screen(positions.getJSONArray(it)) }
                if (editor.onMoveStart(points.first(), points.first())) {
                    points.drop(1).forEach(editor::onMove)
                    editor.onMoveEnd()
                }
            }

            "rotate" -> {
                if (editor.onTurnStart(listOf(screen(step.getJSONArray("at"))))) {
                    editor.onTurn(step.getDouble("clockwise"))
                    editor.onTurnEnd()
                }
            }

            else -> {
                error("Unknown step $name")
            }
        }
    }

    private fun frames(
        step: JSONObject,
        frame: () -> Unit,
    ) = repeat((step.getDouble("seconds") * 10).roundToInt()) {
        time += 100
        frame()
    }

    private fun verify(expected: JSONObject) {
        val state = editor.state.value
        val mode = state.toWire().getValue("mode") as Map<*, *>
        expected.keys().forEach { key ->
            when (key) {
                "items" -> {
                    val poses = expected.getJSONArray(key).objects()
                    assertEquals("items", poses.size, state.items.size)
                    state.items.zip(poses).forEach { (item, pose) -> verify(pose, item.pose) }
                }

                "pending" -> {
                    val pending = checkNotNull(editor.pending) { "nothing is pending" }
                    verify(expected.getJSONObject(key), pending.pose)
                    assertEquals(pending.pose.position, editor.reticle?.position)
                }

                "selected" -> {
                    assertEquals(ArPlacementMode.Selected(state.items[expected.getInt(key)].id), state.mode)
                }

                "events" -> {
                    assertEquals("events", expected.getJSONArray(key).toKotlin(), events)
                }

                else -> {
                    assertEquals(key, expected.get(key), mode[key])
                }
            }
        }
    }

    private fun verify(
        expected: JSONObject,
        pose: ItemPose,
    ) {
        val offset = pose.position - expected.vector("position")
        assertTrue("$expected, but was $pose", sqrt(offset.dot(offset)) < 1e-3)
        val turn = (pose.yawDegrees - expected.getDouble("yaw")).IEEErem(360.0)
        assertEquals("$expected, but was $pose", 0.0, turn, 0.01)
    }

    private fun screen(position: JSONArray) = checkNotNull(camera.point(position.vector()))
}

private fun surface(step: JSONObject) = PlacementSurface.valueOf(step.getString("surface").uppercase())

/** ARCore tells the type of a plane itself; its normal is `zAxis x xAxis`. */
private fun plane(json: JSONObject): SurfacePlane {
    val normal = json.vector("normal")
    val right = json.vector("right")
    val (width, length) = json.getJSONArray("size").let { it.getDouble(0) to it.getDouble(1) }
    val (x, z) = width / 2 to length / 2
    return SurfacePlane(
        type =
            when {
                normal.y > 0.9 -> PlacementSurface.FLOOR
                normal.y < -0.9 -> PlacementSurface.CEILING
                else -> PlacementSurface.WALL
            },
        center = json.vector("center"),
        xAxis = right,
        zAxis = right.cross(normal),
        width = width,
        length = length,
        outline = listOf(-x to -z, x to -z, x to z, -x to z),
    )
}

/** A phone in portrait with the center of the screen on [target]. */
private fun camera(
    position: Vector3,
    target: Vector3,
): CameraView {
    val forward = (target - position).normalized()
    val right = forward.cross(Vector3(0.0, 1.0, 0.0)).normalized()
    return CameraView(CameraPose(position, forward, right.cross(forward)), scaleX = 1.7 / 0.46, scaleY = 1.7)
}

private fun JSONObject.vector(key: String) = getJSONArray(key).vector()

private fun JSONArray.vector() = Vector3(getDouble(0), getDouble(1), getDouble(2))

private fun JSONArray.indices() = 0 until length()

private fun JSONArray.objects() = indices().map(::getJSONObject)
