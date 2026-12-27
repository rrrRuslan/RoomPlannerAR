package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.modelfile.ModelFileCheck
import io.flutter.plugin.common.MethodChannel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ModelFileHandlerTest {
    private val answers = mutableListOf<Any?>()
    private val result =
        mockk<MethodChannel.Result> {
            every { success(captureNullable(answers)) } returns Unit
        }
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_everyCheckResultReachesDart() {
        val wireResults = JSONArray(File("../test/fixtures/model_file_checks.json").readText())
        val expected = List(wireResults.length()) { wireResults.get(it) }
        val paths = mutableListOf<String>()

        ModelFileCheck.entries.forEach { check ->
            ModelFileHandler({ paths += it.path; check }, scope).handle("/models/sofa.glb", result)
        }

        assertEquals(expected, answers)
        assertEquals(List(expected.size) { "/models/sofa.glb" }, paths)
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_closedEngineAndMissingPathAreNotDamage() {
        val handler = ModelFileHandler({ awaitCancellation() }, scope)

        handler.handle("/models/sofa.glb", result)
        assertEquals(emptyList<Any?>(), answers)
        handler.cancel()
        handler.handle(null, result)

        assertEquals(listOf<Any?>("notChecked", "notChecked"), answers)
    }
}
