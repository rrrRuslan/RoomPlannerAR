package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.placement.ArItem
import com.roomplannerar.core.ar.placement.ArModel
import com.roomplannerar.core.ar.placement.ArModelError
import com.roomplannerar.core.ar.placement.ArPlacementEvent
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.ArPlacementState
import com.roomplannerar.core.ar.placement.ItemPose
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.ReticleState
import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.Vector3
import io.flutter.plugin.common.MethodChannel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArEditorHandlerTest {
    private val fake = FakeArSession()
    private val session = MutableStateFlow<ArSession?>(null)
    private val sent = mutableListOf<Map<String, Any>>()
    private val handler = ArEditorHandler(session, CoroutineScope(Dispatchers.Unconfined), sent::add)

    @Test
    fun arPlacement_addAModelFromTheCatalog_everyUpdateReachesDart() {
        val fixture = JSONObject(File("../test/fixtures/ar_editor_updates.json").readText()).toKotlin()
        val chair = arModel(CHAIR)!!
        val mirror = arModel(CHAIR + mapOf("modelId" to "mirror", "surface" to "wall"))!!
        val first = ArItem(1, chair, POSE)
        val one = ArPlacementState(items = listOf(first))
        val two = listOf(first, ArItem(2, chair, POSE))

        val updates =
            mapOf(
                "idleAfterPlacing" to update(one, ArPlacementEvent.Placed(first)),
                "loading" to update(ArPlacementState(ArPlacementMode.Loading(chair))),
                "loadFailed" to
                    update(ArPlacementState(), ArPlacementEvent.LoadFailed(chair, ArModelError.NOT_SHOWN)),
                "pendingOffASurface" to
                    update(ArPlacementState(ArPlacementMode.Pending(mirror, ReticleState.UNSUITABLE))),
                "pendingReady" to update(ArPlacementState(ArPlacementMode.Pending(chair, ReticleState.READY))),
                "selected" to update(ArPlacementState(ArPlacementMode.Selected(2), two)),
                "moved" to update(one, ArPlacementEvent.Moved(first)),
                "rotated" to update(one, ArPlacementEvent.Rotated(first)),
                "deleted" to update(ArPlacementState(), ArPlacementEvent.Deleted(first)),
            )

        // The ids of the items are "a" and "b" in the fixture, and 1 and 2 here.
        assertEquals(fixture, updates.renameItems())
        assertNull(ArPlacementEvent.Cancelled(chair).toWire())
    }

    @Test
    fun arPlacement_confirmPlacement_commandsAndTheirResultsGoThroughTheChannel() {
        session.value = fake
        assertTrue("Nothing before the first change", sent.isEmpty())

        assertNull(call("addModel", CHAIR))
        fake.placement.finishLoading()
        assertEquals(false, call("confirmPlacement"))
        fake.placement.aim(ReticleState.SUITABLE)
        assertEquals(mapOf("surfaceFits" to true, "canConfirm" to false), reticle())
        fake.placement.aim(ReticleState.READY)
        assertEquals(mapOf("surfaceFits" to true, "canConfirm" to true), reticle())
        assertEquals(true, call("confirmPlacement"))

        val placed = mapOf("itemId" to "1", "modelId" to "chair", "version" to 2)
        val event = mapOf("type" to "placed", "model" to placed)
        assertEquals(editor(listOf(placed), mapOf("mode" to "idle"), event), sent.last())

        fake.placement.select(1)
        call("done")
        fake.placement.select(1)
        call("deleteSelected")
        assertEquals(
            editor(emptyList(), mapOf("mode" to "idle"), event + ("type" to "deleted")),
            sent.last(),
        )

        call("addModel", CHAIR)
        call("cancelPlacement")
        assertEquals(editor(emptyList(), mapOf("mode" to "idle")), sent.last())
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelCannotBeShownInTheScene() {
        session.value = fake
        call("addModel", CHAIR)
        fake.placement.failLoading(ArModelError.FILE_NOT_READ)

        val event =
            mapOf("type" to "loadFailed", "modelId" to "chair", "version" to 2, "error" to "fileNotReadable")
        assertEquals(editor(emptyList(), mapOf("mode" to "idle"), event), sent.last())
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_wrongModelIsAnError() {
        session.value = fake
        listOf(null, "chair", CHAIR - "modelId", CHAIR - "version", CHAIR - "filePath", CHAIR + ("surface" to "roof"))
            .forEach { wrong ->
                val result = mockk<MethodChannel.Result>(relaxed = true)
                handler.handle("addModel", wrong, result)
                verify(exactly = 1) { result.error("unknown", any(), null) }
            }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelReachesTheScene() {
        val file = File("/data/chair 2.glb")
        assertEquals(PlacementSurface.FLOOR, arModel(CHAIR)?.surface)
        assertEquals(file, arModel(CHAIR + ("filePath" to file.path))?.file)
    }

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_onlyTheOpenSessionIsHeard() {
        assertNull(call("addModel", CHAIR))
        assertEquals(false, call("confirmPlacement"))
        session.value = fake
        session.value = FakeArSession()
        fake.placement.add(ArModel("2 chair", File("chair.glb"), PlacementSurface.FLOOR))
        assertTrue(sent.isEmpty())

        handler.cancel()
        call("addModel", CHAIR)
        assertTrue(sent.isEmpty())
    }

    private fun update(
        state: ArPlacementState,
        event: ArPlacementEvent? = null,
    ) = state.toWire() + listOfNotNull(event?.toWire()?.let { "event" to it })

    private fun editor(
        placed: List<Any>,
        mode: Map<String, Any>,
        event: Map<String, Any>? = null,
    ) = mapOf("editor" to mapOf("placed" to placed, "mode" to mode) + listOfNotNull(event?.let { "event" to it }))

    private fun reticle(): Map<*, *> {
        val mode = (sent.last()["editor"] as Map<*, *>)["mode"] as Map<*, *>
        return mode.filterKeys { it == "surfaceFits" || it == "canConfirm" }
    }

    private fun Any?.renameItems(): Any? =
        when (this) {
            is Map<*, *> -> mapValues { (key, value) -> if (key == "itemId") NAMES[value] else value.renameItems() }
            is List<*> -> map { it.renameItems() }
            else -> this
        }

    private fun call(
        method: String,
        arguments: Any? = null,
    ): Any? {
        val answers = mutableListOf<Any?>()
        handler.handle(method, arguments, mockk { every { success(captureNullable(answers)) } returns Unit })
        return answers.single()
    }

    private companion object {
        val NAMES = mapOf("1" to "a", "2" to "b")
        val POSE = ItemPose(Vector3(0.0, 0.0, 0.0), 0.0)
        val CHAIR =
            mapOf(
                "modelId" to "chair",
                "version" to 2,
                "filePath" to "/data/chair.glb",
                "surface" to "floor",
                "canHoldItems" to true,
                "canBePlacedOnItem" to false,
            )
    }
}
