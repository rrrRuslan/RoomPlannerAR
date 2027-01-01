package com.roomplannerar.core.ar.modelfile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaceableGlbTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun arPlacement_addAModelFromTheCatalog_copyCanBecomeTranslucent() {
        val source = SyntheticGlb().bytes()
        val copy = folder.newFile("copy.glb")

        PlaceableGlb.read(file(source)).write(copy)

        val bytes = copy.readBytes()
        // Still a model, by the same check as after a download.
        GlbStructure.read(buffer(bytes))
        val materials = json(bytes).getJSONArray("materials")
        (0 until materials.length()).forEach {
            assertEquals("BLEND", materials.getJSONObject(it).getString("alphaMode"))
            assertEquals("$it", materials.getJSONObject(it).getString("name"))
        }
        assertArrayEquals(binary(source), binary(bytes))
        // The engine does not know the escaped slash in "image/png".
        assertFalse(text(bytes).contains("\\/"))
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_originalColorsAreKept() {
        val glb =
            SyntheticGlb().apply {
                first("materials").put("emissiveFactor", JSONArray("[0.5, 0.25, 0]"))
                first(
                    "materials",
                ).getJSONObject("pbrMetallicRoughness").put("baseColorFactor", JSONArray("[1, 0.5, 0, 1]"))
            }

        val colors = PlaceableGlb.read(file(glb.bytes())).colors.first()

        assertEquals(listOf(1f, 0.5f, 0f, 1f), colors.base)
        assertEquals(listOf(0.5f, 0.25f, 0f), colors.emissive)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_colorsByDefault() {
        val colors = PlaceableGlb.read(file(SyntheticGlb().bytes())).colors.first()

        assertEquals(listOf(1f, 1f, 1f, 1f), colors.base)
        assertEquals(listOf(0f, 0f, 0f), colors.emissive)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_wrongFileDoesNotReachTheEngine() {
        val whole = SyntheticGlb().bytes()

        assertThrows(DamagedModelException::class.java) { PlaceableGlb.read(file(whole.copyOf(whole.size / 2))) }
        assertThrows(IOException::class.java) { PlaceableGlb.read(File(folder.root, "missing.glb")) }
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelWithoutMaterialsGetsADefaultOne() {
        val glb =
            SyntheticGlb().apply {
                json.remove("materials")
                primitive().remove("material")
            }
        val copy = folder.newFile("copy.glb")

        val placeable = PlaceableGlb.read(file(glb.bytes()))
        placeable.write(copy)

        assertEquals(listOf(1f, 1f, 1f, 1f), placeable.colors.single().base)
        val document = json(copy.readBytes())
        val material = document.getJSONArray("materials").getJSONObject(0)
        assertEquals("BLEND", material.getString("alphaMode"))
        val primitive =
            document
                .getJSONArray("meshes")
                .getJSONObject(0)
                .getJSONArray("primitives")
                .getJSONObject(0)
        assertEquals(0, primitive.getInt("material"))
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_wrongColorIsADamagedModel() {
        listOf("[1, 0.5, 0]", "[1, 0.5, 0, \"a\"]", "[]").forEach { color ->
            val glb = SyntheticGlb()
            glb.first("materials").getJSONObject("pbrMetallicRoughness").put("baseColorFactor", JSONArray(color))

            assertThrows(color, DamagedModelException::class.java) { PlaceableGlb.read(file(glb.bytes())) }
        }
        val glb = SyntheticGlb().apply { first("materials").put("emissiveFactor", 1) }
        assertThrows(DamagedModelException::class.java) { PlaceableGlb.read(file(glb.bytes())) }
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_copyLeftByAnEndedAppIsReplaced() {
        val copy = file(ByteArray(1_000_000) { 1 })

        PlaceableGlb.read(file(SyntheticGlb().bytes())).write(copy)

        val bytes = copy.readBytes()
        assertEquals(bytes.size, buffer(bytes).getInt(8))
        GlbStructure.read(buffer(bytes))
    }

    private fun file(bytes: ByteArray) = folder.newFile().apply { writeBytes(bytes) }

    private fun buffer(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    private fun text(bytes: ByteArray) = bytes.decodeToString(20, 20 + buffer(bytes).getInt(12))

    private fun json(bytes: ByteArray) = JSONObject(text(bytes))

    private fun binary(bytes: ByteArray) = bytes.copyOfRange(20 + buffer(bytes).getInt(12), bytes.size)
}
