package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.CatalogFixture
import com.roomplannerar.backend.feature.assets.data.DirectoryAssetStore
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import com.roomplannerar.backend.feature.launch.data.ConfiguredLaunchContentSource
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import com.roomplannerar.backend.feature.launch.data.RepositoryCatalogContentSource
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension

/** Таблиця станів гайду (contracts/catalog/README.md, розділ 4) без Spring-контексту. */
@ExtendWith(OutputCaptureExtension::class)
class RepositoryGuidePublicationTest {
    private val mapper = ObjectMapper()
    private val fixture = CatalogFixture().apply { reset() }
    private val properties =
        LaunchProperties(
            publicBaseUrl = ASSET_BASE,
            assetsDir = fixture.assetsDir.toString(),
            catalogLocation = fixture.catalogDir.toUri().toString(),
        )

    private fun publisher() =
        LaunchDocumentPublisher(
            RepositoryCatalogContentSource(properties, mapper, ConfiguredLaunchContentSource(properties, mapper)),
            LaunchDocumentValidator(ASSET_BASE, mapper),
            mapper,
            CatalogFilesCheck(DirectoryAssetStore(fixture.assetsDir)),
        )

    @Test
    fun `userGuide_guideMenuSections_brokenGuideIsNotPublishedAndTheCatalogWorks`(output: CapturedOutput) {
        listOf(
            { fixture.writeRaw("guide", "{ not json") },
            { fixture.writeRaw("guide", "") },
            { fixture.guide(title = "") },
            {
                fixture.guide()
                fixture.delete(fixture.video)
            },
        ).forEach { breakGuide ->
            fixture.reset()
            breakGuide()

            val publisher = publisher()

            publisher.refresh() shouldBe setOf(LaunchDocumentKind.GUIDE)
            publisher.published(LaunchDocumentKind.GUIDE).shouldBeNull()
            publisher.published(LaunchDocumentKind.CATALOG_MODELS).shouldNotBeNull()
        }
        output.out shouldContain "ERROR"
        output.out shouldContain fixture.video.assetId
    }

    @Test
    fun `userGuide_guideMenuSections_previousGuideStaysWhenTheNewOneCannotBePublished`() {
        fixture.guide()
        val publisher = publisher()
        publisher.refresh()
        val previous = publisher.published(LaunchDocumentKind.GUIDE)

        fixture.guide(title = "")
        publisher.refresh() shouldContain LaunchDocumentKind.GUIDE

        publisher.published(LaunchDocumentKind.GUIDE) shouldBe previous
    }

    @Test
    fun `userGuide_guideMenuSections_guideIsPublishedWhenACatalogDocumentIsNot`() {
        fixture.guide()
        fixture.delete(fixture.glb)
        val publisher = publisher()

        val rejected = publisher.refresh()

        rejected shouldContain LaunchDocumentKind.CATALOG_MODELS
        rejected shouldNotContain LaunchDocumentKind.GUIDE
        publisher.published(LaunchDocumentKind.GUIDE).shouldNotBeNull()
    }

    @Test
    fun `userGuide_guideMenuSections_absentGuideIsNotAnError`(output: CapturedOutput) {
        val publisher = publisher()

        publisher.refresh() shouldBe emptySet()

        publisher.published(LaunchDocumentKind.GUIDE)!!.content["topics"].size() shouldBe 0
        output.out shouldNotContain "ERROR"
    }
}
