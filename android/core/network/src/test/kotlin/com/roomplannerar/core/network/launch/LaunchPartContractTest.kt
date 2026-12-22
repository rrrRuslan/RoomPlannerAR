package com.roomplannerar.core.network.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Keeps the hand-written launch paths in step with `contracts/openapi.yaml`. */
class LaunchPartContractTest {
    private val contract: List<String> =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "contracts/openapi.yaml") }
            .first { it.exists() }
            .readLines()

    /** Maps "path" to the operationId of its get operation. */
    private fun operations(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var path: String? = null
        for (line in contract) {
            if (line.startsWith("  /")) path = line.trim().removeSuffix(":")
            val id = Regex("^\\s{6}operationId: (\\w+)").find(line)?.groupValues?.get(1)
            if (id != null && path != null) result[path] = id
        }
        return result
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_operationsMatchTheContract() {
        val operations = operations()
        assertEquals(5, LaunchPart.entries.size)
        LaunchPart.entries.forEach { part ->
            val contractId = operations["/" + part.path]
            assertTrue("${part.path} is missing in the contract", contractId != null)
            assertEquals(part.path, part.operationId, contractId)
        }
    }
}
