package com.roomplannerar.nativeapp

import com.roomplannerar.core.ui.text.formatParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The CI check of translations: every translated string takes the same parameters (count, type, numbers) as the
 * English original, so a mismatch is reported before a release. Runs with `testDebugUnitTest`.
 */
class TranslationResourcesTest {
    // Unit tests run in the module directory; core:testing holds broken fixtures on purpose.
    private val android = File("..").canonicalFile
    private val resourceDirs =
        android
            .walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") && it != File(android, "core/testing") }
            .filter { it.isDirectory && it.name == "res" }
            .toList()

    /** Resource name to text; plural forms are "name/quantity". */
    private fun strings(dir: File): Map<String, String> {
        val result = mutableMapOf<String, String>()
        dir.listFiles().orEmpty().filter { it.extension == "xml" }.forEach { file ->
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            document.elements("string").forEach { result[it.getAttribute("name")] = it.textContent }
            document.elements("plurals").forEach { plural ->
                val items = plural.getElementsByTagName("item")
                repeat(items.length) { index ->
                    val item = items.item(index) as Element
                    result["${plural.getAttribute("name")}/${item.getAttribute("quantity")}"] = item.textContent
                }
            }
        }
        return result
    }

    private fun org.w3c.dom.Document.elements(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }

    private fun mismatches(
        original: Map<String, String>,
        translation: Map<String, String>,
    ): List<String> =
        translation
            .filter { (key, text) ->
                // Each plural form is compared with the English "other", which takes all parameters.
                val english = original[if ('/' in key) key.substringBefore('/') + "/other" else key]
                english == null || formatParameters(text) != formatParameters(english)
            }.keys
            .sorted()

    @Test
    fun localization_PluralAndParameterizedStrings_translationsTakeTheSameParametersAsEnglish() {
        assertTrue(resourceDirs.any { File(it, "values/strings.xml").isFile })
        val broken =
            resourceDirs.flatMap { res ->
                val english = strings(File(res, "values"))
                res
                    .listFiles()
                    .orEmpty()
                    .filter { it.name.startsWith("values-") }
                    .flatMap { dir -> mismatches(english, strings(dir)).map { "${dir.path}: $it" } }
            }
        assertEquals(emptyList<String>(), broken)
    }

    @Test
    fun localization_PluralAndParameterizedStrings_checkReportsMismatchedPlaceholders() {
        val fixtures = File(android, "core/testing/src/main/res")
        assertEquals(
            listOf("testing_size"),
            mismatches(strings(File(fixtures, "values")), strings(File(fixtures, "values-uk"))),
        )
    }
}
