package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.data.DirectoryAssetStore
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class LaunchDocumentPublisherTest {
    private val mapper = ObjectMapper()

    private class MutableSource(
        private val mapper: ObjectMapper,
    ) : LaunchContentSource {
        val docs =
            LaunchDocumentKind.entries
                .associateWith { kind -> mutableListOf<JsonNode>(empty(kind)) }
                .toMutableMap()
        var failing: Set<LaunchDocumentKind> = emptySet()

        private fun empty(kind: LaunchDocumentKind): JsonNode =
            mapper.readTree(
                when (kind) {
                    LaunchDocumentKind.CLIENT_CONFIG -> """{"clients":{}}"""
                    LaunchDocumentKind.CATALOG_MENU -> """{"rooms":[],"categories":[]}"""
                    LaunchDocumentKind.CATALOG_TAGS -> """{"tagTypes":[],"tags":[]}"""
                    LaunchDocumentKind.CATALOG_MODELS -> """{"models":[]}"""
                    LaunchDocumentKind.GUIDE -> """{"topics":[]}"""
                },
            )

        fun set(
            kind: LaunchDocumentKind,
            json: String,
        ) {
            docs[kind] = mutableListOf(mapper.readTree(json))
        }

        override fun load(kind: LaunchDocumentKind): JsonNode {
            if (kind in failing) error("source unavailable")
            return docs.getValue(kind).last()
        }
    }

    private val source = MutableSource(mapper)
    private val publisher =
        LaunchDocumentPublisher(
            source,
            LaunchDocumentValidator(ASSET_BASE, mapper),
            mapper,
            CatalogFilesCheck(DirectoryAssetStore(null)),
        )

    @Test
    fun `app-launch - Launch data parts are validated independently - nothing is published before the first refresh`() {
        LaunchDocumentKind.entries.forEach { publisher.published(it) shouldBe null }
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - valid empty documents are published`() {
        publisher.refresh().shouldContainExactly()

        LaunchDocumentKind.entries.forEach { publisher.published(it) shouldNotBe null }
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - an invalid part does not fail the rest`() {
        source.set(LaunchDocumentKind.GUIDE, """{"topics":[{"id":"x"}]}""")

        val rejected = publisher.refresh()

        rejected.shouldContainExactly(LaunchDocumentKind.GUIDE)
        publisher.published(LaunchDocumentKind.GUIDE) shouldBe null
        publisher.published(LaunchDocumentKind.CATALOG_MODELS) shouldNotBe null
        publisher.published(LaunchDocumentKind.CLIENT_CONFIG) shouldNotBe null
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - a failing source rejects only its part`() {
        source.failing = setOf(LaunchDocumentKind.CATALOG_TAGS)

        publisher.refresh().shouldContainExactly(LaunchDocumentKind.CATALOG_TAGS)

        publisher.published(LaunchDocumentKind.CATALOG_TAGS) shouldBe null
        publisher.published(LaunchDocumentKind.CATALOG_MENU) shouldNotBe null
    }

    @Test
    fun `app-launch - Launch data cache - the previous valid document stays published when a new version is invalid`() {
        publisher.refresh()
        val before = publisher.published(LaunchDocumentKind.CLIENT_CONFIG)

        source.set(LaunchDocumentKind.CLIENT_CONFIG, """{"clients":{"androidNative":{"minVersion":"abc"}}}""")
        publisher.refresh().shouldContainExactly(LaunchDocumentKind.CLIENT_CONFIG)

        publisher.published(LaunchDocumentKind.CLIENT_CONFIG) shouldBe before
    }

    @Test
    fun `app-launch - Forced update blocks the app - changed versions are published without a new app build`() {
        source.set(LaunchDocumentKind.CLIENT_CONFIG, """{"clients":{"androidNative":{"minVersion":"2.0.0"}}}""")
        publisher.refresh()
        val first = publisher.published(LaunchDocumentKind.CLIENT_CONFIG)!!

        source.set(LaunchDocumentKind.CLIENT_CONFIG, """{"clients":{"androidNative":{"minVersion":"2.1.0"}}}""")
        publisher.refresh()
        val second = publisher.published(LaunchDocumentKind.CLIENT_CONFIG)!!

        second.content["clients"]["androidNative"]["minVersion"].asText() shouldBe "2.1.0"
        (second.etag == first.etag) shouldBe false
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - ETag depends on content and not on key order or refreshes`() {
        source.set(LaunchDocumentKind.CLIENT_CONFIG, """{"clients":{"flutterIos":{"minVersion":"1.0.0","recommendedVersion":"1.1.0"}}}""")
        publisher.refresh()
        val first = publisher.published(LaunchDocumentKind.CLIENT_CONFIG)!!

        source.set(LaunchDocumentKind.CLIENT_CONFIG, """{"clients":{"flutterIos":{"recommendedVersion":"1.1.0","minVersion":"1.0.0"}}}""")
        publisher.refresh()
        publisher.refresh()

        publisher.published(LaunchDocumentKind.CLIENT_CONFIG)!!.etag shouldBe first.etag
        first.etag.length shouldBe 34
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - lookup answers 503 state 304 or the document`() {
        val service = LaunchDataService(publisher)
        service.lookup(LaunchDocumentKind.GUIDE, null) shouldBe LaunchLookup.Unavailable

        publisher.refresh()
        val document = publisher.published(LaunchDocumentKind.GUIDE)!!

        service.lookup(LaunchDocumentKind.GUIDE, null) shouldBe LaunchLookup.Fresh(document)
        service.lookup(LaunchDocumentKind.GUIDE, "\"other\"") shouldBe LaunchLookup.Fresh(document)
        service.lookup(LaunchDocumentKind.GUIDE, document.etag) shouldBe LaunchLookup.NotModified(document)
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - models referencing unknown tags are not published`() {
        source.set(
            LaunchDocumentKind.CATALOG_MODELS,
            MODEL_WITH_TAG,
        )
        publisher.refresh().shouldContainExactly(LaunchDocumentKind.CATALOG_MODELS)

        source.set(
            LaunchDocumentKind.CATALOG_TAGS,
            """{"tagTypes":[],"tags":[{"id":"44444444-4444-4444-8444-000000000001","name":"t",""" +
                """"typeId":"33333333-3333-4333-8333-000000000001"}]}""",
        )
        publisher.refresh().shouldContainExactly()
        publisher.published(LaunchDocumentKind.CATALOG_MODELS) shouldNotBe null
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - tags of a rejected document do not count`() {
        source.set(LaunchDocumentKind.CATALOG_MODELS, MODEL_WITH_TAG)
        // The tag has the id the model needs, but no name or type, so the tags document itself is rejected.
        source.set(LaunchDocumentKind.CATALOG_TAGS, """{"tagTypes":[],"tags":[{"id":"44444444-4444-4444-8444-000000000001"}]}""")

        publisher.refresh() shouldBe setOf(LaunchDocumentKind.CATALOG_TAGS, LaunchDocumentKind.CATALOG_MODELS)
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - tags used by published models are not removed`() {
        source.set(LaunchDocumentKind.CATALOG_TAGS, TAGS_WITH_TAG)
        source.set(LaunchDocumentKind.CATALOG_MODELS, MODEL_WITH_TAG)
        publisher.refresh().shouldContainExactly()

        source.set(LaunchDocumentKind.CATALOG_TAGS, """{"tagTypes":[],"tags":[]}""")
        publisher.refresh().shouldContainExactly(LaunchDocumentKind.CATALOG_TAGS)
        publisher
            .published(LaunchDocumentKind.CATALOG_TAGS)!!
            .content
            .get("tags")
            .size() shouldBe 1

        // Once the models stop using the tag, both documents are published together.
        source.set(LaunchDocumentKind.CATALOG_MODELS, """{"models":[]}""")
        publisher.refresh().shouldContainExactly()
        publisher
            .published(LaunchDocumentKind.CATALOG_TAGS)!!
            .content
            .get("tags")
            .size() shouldBe 0
    }
}

private const val TAGS_WITH_TAG = """{"tagTypes":[],"tags":[{"id":"44444444-4444-4444-8444-000000000001","name":"t"}]}"""

private val MODEL_WITH_TAG =
    """{"models":[{"id":"55555555-5555-4555-8555-000000000001","name":"A","version":1,"categoryId":"22222222-2222-4222-8222-000000000001",
              "tagIds":["44444444-4444-4444-8444-000000000001"],"placement":{"surface":"floor"},
              "dimensions":{"width":1,"height":1,"depth":1},
              "files":{"android":{"url":"$ASSET_BASE/api/v1/assets/66666666-6666-4666-8666-000000000002","format":"glb","sizeBytes":1,"sha256":"${"a".repeat(
        64,
    )}"}}}]}"""
