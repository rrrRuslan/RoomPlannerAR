package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.MAX_BODY_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchDocumentValidatorTest {
    private val id = "123e4567-e89b-12d3-a456-426614174000"

    private fun valid(
        part: LaunchPart,
        json: String,
    ) = LaunchDocumentValidator.isValid(part, json.toByteArray())

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_validEmptyCatalog() {
        assertTrue(valid(LaunchPart.Menu, """{"rooms":[],"categories":[]}"""))
        assertTrue(valid(LaunchPart.Models, """{"models":[]}"""))
        assertTrue(valid(LaunchPart.Tags, """{"tagTypes":[],"tags":[]}"""))
        assertTrue(valid(LaunchPart.Guide, """{"topics":[]}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_oneInvalidPartDoesNotInvalidateTheOthers() {
        assertFalse(valid(LaunchPart.Tags, """{"tagTypes":[]}"""))
        assertTrue(valid(LaunchPart.Models, """{"models":[{"id":"$id","name":"Sofa","version":3}]}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_structureViolationsMakeThePartInvalid() {
        assertFalse(valid(LaunchPart.Models, "[]"))
        assertFalse(valid(LaunchPart.Models, "not json"))
        assertFalse(valid(LaunchPart.Models, """{"models":{}}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":null}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"name":"no id"}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"not-a-uuid"}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":null}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","categoryId":"x"}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","tagIds":["x"]}]}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_scalarTypesAreStrict() {
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","version":"12"}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","version":1.5}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","version":1e3}]}"""))
        assertFalse(valid(LaunchPart.Models, """{"models":[{"id":"$id","version":9223372036854775808}]}"""))
        assertFalse(valid(LaunchPart.Menu, """{"rooms":[{"id":"$id","active":"true"}],"categories":[]}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_lenientCasesStayValid() {
        assertTrue(valid(LaunchPart.Models, """{"models":[{"id":"${id.uppercase()}","name":null,"extra":1}]}"""))
        assertTrue(valid(LaunchPart.ClientConfig, """{"clients":{}}"""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_notUtf8IsInvalid() {
        val body = """{"models":[]}""".toByteArray() + byteArrayOf(0xC3.toByte())
        assertFalse(LaunchDocumentValidator.isValid(LaunchPart.Models, body))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_oversizedResponseIsInvalid() {
        val padding = " ".repeat(MAX_BODY_BYTES - """{"models":[]}""".length)
        val exact = ("""{"models":[]}""" + padding).toByteArray()
        assertEquals(MAX_BODY_BYTES, exact.size)
        assertTrue(LaunchDocumentValidator.isValid(LaunchPart.Models, exact))
        assertFalse(LaunchDocumentValidator.isValid(LaunchPart.Models, exact + byteArrayOf(' '.code.toByte())))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_deepNestingIsRejectedNotCrashing() {
        val deep = "[".repeat(100_000) + "]".repeat(100_000)
        assertFalse(valid(LaunchPart.Models, deep))
    }
}
