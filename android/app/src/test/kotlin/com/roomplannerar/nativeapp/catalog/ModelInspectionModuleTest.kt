package com.roomplannerar.nativeapp.catalog

import com.roomplannerar.core.ar.modelfile.ModelFileCheck
import com.roomplannerar.core.data.catalog.ModelInspection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class ModelInspectionModuleTest {
    private val file = File("model.glb")

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_everyResultOfThe3dCheckKeepsItsMeaning() {
        val found =
            ModelFileCheck.entries.map { result ->
                val inspector =
                    ModelInspectionModule.modelFileInspector { checked ->
                        assertEquals(file, checked)
                        result
                    }
                result to runBlocking { inspector.inspect(file) }
            }
        assertEquals(
            listOf(
                ModelFileCheck.READY to ModelInspection.Ready,
                ModelFileCheck.DAMAGED to ModelInspection.Damaged,
                ModelFileCheck.NOT_CHECKED to ModelInspection.NotChecked,
            ),
            found,
        )
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_aCancelledCheckStaysCancelled() {
        val inspector = ModelInspectionModule.modelFileInspector { throw CancellationException() }
        assertThrows(CancellationException::class.java) { runBlocking { inspector.inspect(file) } }
    }
}
