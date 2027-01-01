@file:Suppress("DEPRECATION") // The JUnit 3 of the platform needs no new dependencies.

package com.roomplannerar.core.ar.modelfile

import android.test.InstrumentationTestCase
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The whole check with the real glTF engine. It needs no GPU and no AR, so an emulator is enough. */
class FilamentModelEngineTest : InstrumentationTestCase() {
    @Suppress("ktlint:standard:function-naming")
    fun test_modelCatalog_modelDownloadFailuresAreReported_engineOpensAValidFile() {
        assertEquals(ModelFileCheck.READY, check { })
        assertEquals(ModelFileCheck.READY, check { primitive().remove("indices") })
        assertEquals(ModelFileCheck.READY, check { twoNodes() })
    }

    @Suppress("ktlint:standard:function-naming")
    fun test_modelCatalog_modelDownloadFailuresAreReported_engineRefusesAWrongFile() {
        assertEquals(ModelFileCheck.DAMAGED, check { primitive().put("material", 7) })
        assertEquals(ModelFileCheck.DAMAGED, check { color().put("index", 7) })
        assertEquals(ModelFileCheck.DAMAGED, check { json.put("scene", 7) })
        // Flat, and scaled to nothing.
        assertEquals(ModelFileCheck.DAMAGED, check { first("accessors").put("max", JSONArray("[1, 1, 0]")) })
        assertEquals(ModelFileCheck.DAMAGED, check { first("nodes").put("scale", JSONArray("[0, 0, 0]")) })
    }

    /** Each of these ended the process when it reached the engine. */
    @Suppress("ktlint:standard:function-naming")
    fun test_modelCatalog_modelDownloadFailuresAreReported_wrongTypesDoNotEndTheProcess() {
        val bytes = check { json.getJSONArray("accessors").getJSONObject(2).put("componentType", 5120) }
        assertEquals(ModelFileCheck.DAMAGED, bytes)
        assertEquals(ModelFileCheck.DAMAGED, check { primitive().getJSONObject("attributes").put("JOINTS_0", 0) })
        assertEquals(ModelFileCheck.DAMAGED, check { color().put("texCoord", 8) })
    }

    @Suppress("ktlint:standard:function-naming")
    fun test_arPlacement_addAModelFromTheCatalog_engineOpensTheTranslucentCopy() {
        val source = File.createTempFile("model", ".glb", instrumentation.targetContext.cacheDir)
        val copy = File.createTempFile("copy", ".glb", instrumentation.targetContext.cacheDir)
        try {
            source.writeBytes(SyntheticGlb().bytes())
            PlaceableGlb.read(source).write(copy)
            assertEquals(ModelFileCheck.READY, runBlocking { GlbFileChecker().check(copy) })
        } finally {
            source.delete()
            copy.delete()
        }
    }

    private fun check(change: SyntheticGlb.() -> Unit): ModelFileCheck {
        val file = File.createTempFile("model", ".glb", instrumentation.targetContext.cacheDir)
        try {
            file.writeBytes(SyntheticGlb().apply(change).bytes())
            return runBlocking { GlbFileChecker().check(file) }
        } finally {
            file.delete()
        }
    }

    private fun SyntheticGlb.twoNodes() {
        json.put("nodes", JSONArray("""[{"mesh": 0}, {"mesh": 0}]"""))
        first("scenes").put("nodes", JSONArray("[0, 1]"))
    }

    private fun SyntheticGlb.color(): JSONObject =
        first("materials").getJSONObject("pbrMetallicRoughness").getJSONObject("baseColorTexture")
}
