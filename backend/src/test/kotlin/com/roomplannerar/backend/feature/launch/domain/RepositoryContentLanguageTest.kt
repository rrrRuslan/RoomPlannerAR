package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import org.junit.jupiter.api.Test

/** Тексти, які потрапляють в образ: назви каталогу, тегів, меню й гайду лише латиницею. */
class RepositoryContentLanguageTest {
    private val mapper = ObjectMapper()

    private val documents =
        listOf("catalog", "launch/dev-seed")
            .flatMap { directory -> listOf("catalog-menu", "catalog-tags", "catalog-models", "guide").map { "/$directory/$it.json" } }
            .mapNotNull { path -> javaClass.getResourceAsStream(path)?.use { mapper.readTree(it) } }

    @Test
    fun `localization_backendContentLanguage_repositoryTextsHaveOnlyLatinLetters`() {
        val texts = documents.flatMap { it.findValues("name") + it.findValues("title") }.map { it.asText() }

        texts.shouldNotBeEmpty()
        texts
            .filter { text -> text.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN } }
            .shouldBeEmpty()
    }
}
