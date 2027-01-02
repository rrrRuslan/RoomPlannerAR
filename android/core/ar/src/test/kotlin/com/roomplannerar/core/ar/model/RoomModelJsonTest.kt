package com.roomplannerar.core.ar.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.InputStream

/** Reads the examples of `contracts/examples/room-model/`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomModelJsonTest {
    private val examples = File("../../../contracts/examples/room-model")
    private val guided = File(examples, "android-guided-l-shape.json").readText()
    private val automatic = File(examples, "ios-automatic-with-objects.json").readText()

    @Test
    fun roomScan_savedScanContent_androidScanWithoutObjects() {
        val model = read(guided)

        assertEquals(ScanMode.GUIDED, model.scanMode)
        assertEquals(listOf(6.0, 2.0, 3.0, 2.0, 3.0, 4.0), model.walls.map { it.lengthMeters })
        assertTrue(model.walls.all { it.heightMeters == 2.5 && it.thicknessMeters == null })
        val (door, window) = model.openings
        assertEquals(OpeningType.DOOR to 0.0, door.type to door.sillHeightMeters)
        assertEquals(OpeningType.WINDOW to 0.9, window.type to window.sillHeightMeters)
        assertTrue(model.objects.isEmpty())
        assertNull(model.floorOutline)
    }

    @Test
    fun roomScan_savedScanContent_iosScanWithFurniture() {
        val model = read(automatic)

        assertEquals(ScanMode.AUTOMATIC, model.scanMode)
        val bed = model.objects.first()
        assertEquals(RoomObjectCategory.BED, bed.category)
        assertEquals(FloorPoint(-0.972, 0.436), bed.position)
        assertEquals(
            listOf(1.5708, 1.612, 2.034, 0.548),
            with(bed) {
                listOf(rotationRadians, widthMeters, depthMeters, heightMeters)
            },
        )
        assertEquals(RoomObjectCategory.OTHER, model.objects.last().category)
        assertEquals(4, model.floorOutline?.size)
    }

    @Test
    fun roomScan_savedScanContent_writtenModelIsReadBack() {
        listOf(guided, automatic).map(::read).forEach { model ->
            assertEquals(model, read(String(RoomModelJson.write(model))))
        }
        // The same JSON as the example, not only the same model.
        listOf(guided, automatic).forEach {
            assertEquals(JSONObject(it).sorted(), JSONObject(String(RoomModelJson.write(read(it)))).sorted())
        }
    }

    @Test
    fun roomScan_savedScanContent_everyCategoryAndUnknownOpeningHeight() {
        val categories =
            listOf("bathtub", "bed", "chair", "dishwasher", "fireplace", "oven", "refrigerator", "sink", "sofa") +
                listOf("stairs", "storage", "stove", "table", "television", "toilet", "washerDryer", "other")
        val read = categories.map { read(automatic.replace(""""bed"""", """"$it"""")).objects.first().category }
        assertEquals(RoomObjectCategory.entries, read)

        val model = read(guided.replace(""""height": 2.1""", """"sillHeight": 0"""))
        assertNull(model.openings.first().heightMeters)
        assertFalse(String(RoomModelJson.write(model)).contains("null"))
        assertEquals(model, read(String(RoomModelJson.write(model))))
    }

    @Test
    fun roomScan_savedScanContent_invalidExamplesAreRejected() {
        val files = checkNotNull(File(examples, "invalid").listFiles())
        assertTrue(files.isNotEmpty())
        files.forEach { assertRejected(it.readText()) }
    }

    @Test
    fun roomScan_savedScanContent_newerVersionIsRefusedBeforeTheRest() {
        val newer = JSONObject().put("schemaVersion", 2).put("rooms", 1).toString()

        assertTrue(assertRejected(newer).message.orEmpty().startsWith("Version 2"))
    }

    @Test
    fun roomScan_savedScanContent_brokenJsonIsRejected() {
        listOf(
            "",
            "[]",
            guided.dropLast(3),
            "$guided{}",
            guided.replaceFirst(""""height": 2.5""", """"height": NaN"""),
            guided.replaceFirst(""""height": 2.5""", """"height": 1e999"""),
            guided.replaceFirst(""""height": 2.5""", """"height": null"""),
            guided.replaceFirst(""""height": 2.5""", """"height": 2.5, "color": 1"""),
            guided.replace(""""sillHeight": 0.9""", """"offset": 1"""),
            guided.replace(""""objects": []""", """"objects": null"""),
            guided.replace(""""door"""", """"gate""""),
            automatic.replace(""""bed"""", """"spaceship""""),
        ).forEach { assertRejected(it) }
    }

    @Test
    fun roomScan_savedScanContent_sizeIsCheckedBeforeParsing() {
        val padding = RoomModelJson.MAX_BYTES - guided.length
        assertEquals(read(guided), read(guided + " ".repeat(padding)))
        assertRejected(guided + " ".repeat(padding + 1))

        var taken = 0
        val endless =
            object : InputStream() {
                override fun read(): Int = ' '.code.also { taken++ }
            }
        assertThrows(RoomModelException::class.java) { RoomModelJson.read(endless) }
        assertEquals(RoomModelJson.MAX_BYTES + 1, taken)
    }

    private fun read(json: String) = RoomModelJson.read(json.byteInputStream())

    private fun assertRejected(json: String): RoomModelException =
        assertThrows(json.take(300), RoomModelException::class.java) { read(json) }

    /** Numbers as numbers and names in order, so that 2 and 2.0 are the same. */
    private fun Any?.sorted(): Any? =
        when (this) {
            is JSONObject -> keys().asSequence().toSortedSet().associateWith { get(it).sorted() }
            is JSONArray -> List(length()) { get(it).sorted() }
            is Number -> toDouble()
            else -> this
        }
}
