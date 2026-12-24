package com.roomplannerar.core.data.gallery

import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.Locale

class NameSearchTest {
    private val items =
        listOf("Kitchen", "Old kitchen", "Bedroom", "DINING").map {
            GalleryItem(it, GalleryItemKind.Design, it, Instant.EPOCH)
        }

    private fun found(query: String) = searchByName(items, query).map { it.name }

    @Test
    fun gallery_searchByName_matchingItems() {
        assertEquals(listOf("Kitchen", "Old kitchen"), found("KITCH"))
    }

    @Test
    fun gallery_searchByName_noResults() {
        assertEquals(emptyList<String>(), found("garage"))
    }

    @Test
    fun gallery_searchByName_emptyQueryMatchesAll() {
        assertEquals(items, searchByName(items, ""))
    }

    @Test
    fun gallery_searchByName_caseDoesNotDependOnTheDeviceLanguage() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR")) // "i".uppercase() is "İ" there
        try {
            assertEquals(listOf("DINING"), found("dining"))
            assertEquals(listOf("Kitchen", "Old kitchen"), found("KITCHEN"))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
