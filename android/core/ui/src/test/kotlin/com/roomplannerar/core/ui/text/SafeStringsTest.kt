package com.roomplannerar.core.ui.text

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.roomplannerar.core.testing.R as TestingR

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SafeStringsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun rooms(count: Int) = context.safeQuantityString(TestingR.plurals.testing_rooms, count, "$count")

    @Test
    fun localization_PluralAndParameterizedStrings_englishSingularAndPlural() {
        assertEquals(listOf("0 rooms", "1 room", "2 rooms"), listOf(0, 1, 2).map(::rooms))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_languageWithMorePluralForms() {
        assertEquals(listOf("one:1", "few:3", "many:5", "one:21"), listOf(1, 3, 5, 21).map(::rooms))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_missingPluralFormUsesOther() {
        assertEquals("other:3", context.safeQuantityString(TestingR.plurals.testing_walls, 3, "3"))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_missingOtherFormShowsEnglish() {
        assertEquals("5 doors", context.safeQuantityString(TestingR.plurals.testing_doors, 5, "5"))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_malformedTranslationShowsEnglish() {
        assertEquals("2 done", context.safeString(TestingR.string.testing_done, "2"))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_translationMayReorderParameters() {
        assertEquals("B отримує A", context.safeString(TestingR.string.testing_move, "A", "B"))
    }

    @Test
    @Config(qualifiers = "uk")
    fun localization_PluralAndParameterizedStrings_mismatchedPlaceholdersShowEnglish() {
        assertEquals("2 by 3", context.safeString(TestingR.string.testing_size, "2", "3"))
    }

    @Test
    fun localization_PluralAndParameterizedStrings_parametersAreComparedByNumberAndType() {
        assertEquals(formatParameters("%s of %s, 100%%"), formatParameters("%2\$s: %1\$s"))
        assertEquals(setOf("1:d", "2:s"), formatParameters("%1\$02d %2\$s"))
        assertEquals(setOf("1:s"), formatParameters("%s or %<s"))
    }
}
