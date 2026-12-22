package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.MAX_BODY_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HEAD = """{"models":[],"x":"""
private const val KEY_OBJECT = """{"a":"""

class StrictJsonTest {
    private fun models(extra: String) = """{"models":[],"x":$extra}"""

    private fun valid(json: String) = LaunchDocumentValidator.isValid(LaunchPart.Models, json.toByteArray())

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_nonJsonLiteralsAreRejected() {
        listOf("abc", "NaN", "Infinity", "-Infinity", "01", ".5", "+1", "1.", "1e", "0x10", "-", "tru", "'a'", "/*c*/1")
            .forEach { assertFalse(it, valid(models(it))) }
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_validJsonValuesAreAccepted() {
        listOf(
            "0",
            "-0",
            "1",
            "-12.5e+3",
            "1E2",
            "true",
            "false",
            "null",
            """"a\n\u00e9\ud800"""",
            "[1, {\"a\" : []}]",
        ).forEach { assertTrue(it, valid(models(it))) }
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_numbersInTypedFieldsFollowTheGrammar() {
        val id = "123e4567-e89b-12d3-a456-426614174000"
        assertTrue(valid("""{"models":[{"id":"$id","version":3}]}"""))
        assertFalse(valid("""{"models":[{"id":"$id","version":01}]}"""))
        assertFalse(valid("""{"models":[{"id":"$id","version":NaN}]}"""))
        assertFalse(valid("""{"models":[{"id":"$id","scale":Infinity}]}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_rawControlCharactersAndBadEscapesInStringsAreRejected() {
        assertFalse(valid("""{"models":[],"x":"a${'\u0001'}b"}"""))
        assertFalse(valid("""{"models":[],"x":"a${'\n'}b"}"""))
        assertFalse(valid("""{"models":[],"x":"\x"}"""))
        assertFalse(valid("""{"models":[],"x":"\u12G4"}"""))
        assertFalse(valid("""{"models":[],"x":"unterminated}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_structureErrorsAreRejected() {
        listOf(
            """{"models":[],}""",
            """{"models":[] "x":1}""",
            """{"models":[]} x""",
            """{"models":[],"x":[1,]}""",
            "",
            " ",
        ).forEach { assertFalse(it, valid(it)) }
        assertFalse(valid("\uFEFF{\"models\":[]}"))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_nestingLimitIsTheSameForObjectsAndArrays() {
        val limit = StrictJson.MAX_DEPTH

        fun nested(
            levels: Int,
            open: (Int) -> String,
            close: (Int) -> String,
        ) = (0 until levels).joinToString("") { open(it) } + "1" + (levels - 1 downTo 0).joinToString("") { close(it) }
        // One level is taken by the document object itself.
        val arrays = { n: Int -> nested(n, { "[" }, { "]" }) }
        val objects = { n: Int -> nested(n, { "{\"a\":" }, { "}" }) }
        val mixed = { n: Int -> nested(n, { if (it % 2 == 0) "[" else "{\"a\":" }, { if (it % 2 == 0) "]" else "}" }) }
        listOf(arrays, objects, mixed).forEach { make ->
            assertTrue(valid(models(make(limit - 1))))
            assertFalse(valid(models(make(limit))))
        }
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_hugeNestingUpToTheBodyLimitIsRejectedQuickly() {
        val prefixObjects = HEAD + KEY_OBJECT.repeat((MAX_BODY_BYTES - 64) / 6)
        val alternating = HEAD + "[$KEY_OBJECT".repeat((MAX_BODY_BYTES - 64) / 7)
        val arrays = HEAD + "[".repeat(MAX_BODY_BYTES - 64)
        listOf(prefixObjects, alternating, arrays).forEach {
            assertTrue(it.length <= MAX_BODY_BYTES)
            val start = System.nanoTime()
            assertFalse(valid(it)) // unterminated and too deep
            assertTrue("took too long", (System.nanoTime() - start) / 1_000_000 < 2_000)
        }
        val closedObjects = HEAD + KEY_OBJECT.repeat(200_000) + "1" + "}".repeat(200_000) + "}"
        assertEquals(false, valid(closedObjects))
    }
}
