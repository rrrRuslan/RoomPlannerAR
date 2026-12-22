package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import java.io.File
import java.util.UUID

class LaunchDocumentValidatorTest {
    private val mapper = ObjectMapper()
    private val validator = LaunchDocumentValidator(ASSET_BASE, mapper)
    private val tagIds: Set<UUID> by lazy { CatalogTagsRules.tagIds(seed("catalog-tags")) }

    private fun seed(name: String): JsonNode =
        mapper.readTree(
            javaClass
                .getResourceAsStream("/launch/dev-seed/$name.json")!!
                .readBytes()
                .toString(Charsets.UTF_8)
                .replace("{{assetBaseUrl}}", ASSET_BASE),
        )

    private fun parse(json: String): JsonNode = mapper.readTree(json)

    private fun violations(
        kind: LaunchDocumentKind,
        document: JsonNode,
    ) = validator.validate(kind, document, ReferenceData(tagIds))

    private fun model(change: (ObjectNode) -> Unit): List<String> {
        val doc = seed("catalog-models")
        change(doc["models"][0] as ObjectNode)
        return violations(LaunchDocumentKind.CATALOG_MODELS, doc)
    }

    private fun topic(change: (ObjectNode) -> Unit): List<String> {
        val doc = seed("guide")
        change(doc["topics"][0] as ObjectNode)
        return violations(LaunchDocumentKind.GUIDE, doc)
    }

    private fun config(json: String) = violations(LaunchDocumentKind.CLIENT_CONFIG, parse(json))

    private infix fun List<String>.mention(path: String) {
        (any { it.startsWith("$path:") }) shouldBe true
    }

    private fun obj(node: JsonNode) = node as ObjectNode

    // --- app-launch: Launch data parts are validated independently ---

    @Test
    fun `app-launch - Launch data parts are validated independently - dev seed documents satisfy the import rules`() {
        violations(LaunchDocumentKind.CATALOG_MENU, seed("catalog-menu")).shouldBeEmpty()
        violations(LaunchDocumentKind.CATALOG_TAGS, seed("catalog-tags")).shouldBeEmpty()
        violations(LaunchDocumentKind.CATALOG_MODELS, seed("catalog-models")).shouldBeEmpty()
        violations(LaunchDocumentKind.GUIDE, seed("guide")).shouldBeEmpty()
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - empty catalog is valid`() {
        violations(LaunchDocumentKind.CATALOG_MODELS, parse("""{"models":[]}""")).shouldBeEmpty()
        violations(LaunchDocumentKind.CATALOG_MENU, parse("""{"rooms":[],"categories":[]}""")).shouldBeEmpty()
        violations(LaunchDocumentKind.CATALOG_TAGS, parse("""{"tagTypes":[],"tags":[]}""")).shouldBeEmpty()
        violations(LaunchDocumentKind.GUIDE, parse("""{"topics":[]}""")).shouldBeEmpty()
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - document structure violations make the whole document invalid`() {
        violations(LaunchDocumentKind.CATALOG_MODELS, parse("[]")) mention "$"
        violations(LaunchDocumentKind.CATALOG_MODELS, parse("""{}""")) mention "$.models"
        violations(LaunchDocumentKind.CATALOG_MODELS, parse("""{"models":{}}""")) mention "$.models"
        violations(LaunchDocumentKind.CATALOG_MODELS, parse("""{"models":[1]}""")) mention "$.models[0]"
        violations(LaunchDocumentKind.CATALOG_MENU, parse("""{"rooms":[]}""")) mention "$.categories"
        violations(LaunchDocumentKind.GUIDE, parse("""{"topics":[{"id":"not-a-uuid"}]}""")) mention "$.topics[0].id"
        violations(LaunchDocumentKind.CLIENT_CONFIG, parse("[]")) mention "$"
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - oversized document is not published`() {
        val big = mapper.createObjectNode()
        big.putArray("models")
        big.put("padding", "x".repeat(LaunchDocumentValidator.MAX_DOCUMENT_BYTES))

        violations(LaunchDocumentKind.CATALOG_MODELS, big) shouldBe listOf("$: document exceeds 4194304 bytes")
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - violation messages never echo document values`() {
        val result = model { it.put("name", "secret-name-".repeat(20)) }

        result mention "$.models[0].name"
        result.joinToString() shouldNotContain "secret-name"
    }

    // --- app-launch: client configuration (Forced update, Soft update, Version comparison) ---

    @Test
    fun `app-launch - Forced update blocks the app - valid per-client versions and links are accepted`() {
        config(
            """{"clients":{
                "androidNative":{"minVersion":"2.1.0","recommendedVersion":"2.2","storeUrl":"market://details?id=com.roomplannerar.native"},
                "flutterIos":{"minVersion":"1.4.0-beta+7","recommendedVersion":"2","storeUrl":"itms-apps://apps.apple.com/app/id1"},
                "flutterAndroid":{"minVersion":"1.4.0","recommendedVersion":"1.5.0"}}}""",
        ).shouldBeEmpty()
        config("""{"clients":{}}""").shouldBeEmpty()
    }

    @Test
    fun `app-launch - Soft update can be postponed - minimum above recommended is publishable`() {
        config("""{"clients":{"androidNative":{"minVersion":"2.3.0","recommendedVersion":"2.2.0"}}}""").shouldBeEmpty()
    }

    @Test
    fun `app-launch - Version comparison - invalid version values are not published`() {
        config("""{"clients":{"androidNative":{"minVersion":"abc"}}}""") mention "$.clients.androidNative.minVersion"
        config("""{"clients":{"flutterIos":{"recommendedVersion":"1.2.3.4"}}}""") mention "$.clients.flutterIos.recommendedVersion"
        config("""{"clients":{"flutterIos":{"minVersion":"${"1".repeat(33)}"}}}""") mention "$.clients.flutterIos.minVersion"
        config("""{"clients":{"flutterIos":{"minVersion":12}}}""") mention "$.clients.flutterIos.minVersion"
    }

    @Test
    fun `app-launch - Update action opens the store page - store links outside the allowed forms are not published`() {
        config("""{"clients":{"androidNative":{"storeUrl":"http://play.google.com/store/apps/details?id=x"}}}""") mention
            "$.clients.androidNative.storeUrl"
        config("""{"clients":{"flutterIos":{"storeUrl":"https://evil.example/app"}}}""") mention "$.clients.flutterIos.storeUrl"
        config("""{"clients":{"flutterIos":{"storeUrl":"https://apps.apple.com/${"a".repeat(2048)}"}}}""") mention
            "$.clients.flutterIos.storeUrl"
    }

    @Test
    fun `app-launch - Update action opens the store page - Flutter Android has no store link`() {
        config("""{"clients":{"flutterAndroid":{"storeUrl":"https://play.google.com/store/apps/details?id=x"}}}""") mention
            "$.clients.flutterAndroid.storeUrl"
    }

    @Test
    fun `app-launch - Forced update blocks the app - client entry must be an object`() {
        config("""{"clients":{"androidNative":"2.0.0"}}""") mention "$.clients.androidNative"
        config("""{"clients":[]}""") mention "$"
    }

    // --- model-catalog: import rules behind "Catalog items without required data are hidden" ---

    @Test
    fun `model-catalog - Catalog items without required data are hidden - menu items must satisfy name length and references`() {
        val menu = seed("catalog-menu")
        obj(menu["rooms"][0]).put("name", "")
        obj(menu["rooms"][1]).putArray("categoryIds").add("22222222-2222-4222-8222-0000000000ff")
        obj(menu["categories"][0]).put("name", "n".repeat(101))
        obj(menu["categories"][2]).put("id", menu["categories"][1]["id"].asText())

        val result = violations(LaunchDocumentKind.CATALOG_MENU, menu)

        result mention "$.rooms[0].name"
        result mention "$.rooms[1].categoryIds"
        result mention "$.categories[0].name"
        result mention "$.categories[2].id"
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - menu limits and list shapes are enforced`() {
        val rooms = (1..101).joinToString(",") { """{"id":"11111111-1111-4111-8111-${"%012d".format(it)}","name":"R"}""" }
        violations(LaunchDocumentKind.CATALOG_MENU, parse("""{"rooms":[$rooms],"categories":[]}""")) mention "$.rooms"

        val dup = """["22222222-2222-4222-8222-000000000001","22222222-2222-4222-8222-000000000001"]"""
        val categories = """[{"id":"22222222-2222-4222-8222-000000000001","name":"C"}]"""
        violations(
            LaunchDocumentKind.CATALOG_MENU,
            parse("""{"rooms":[{"id":"11111111-1111-4111-8111-000000000001","name":"R","categoryIds":$dup}],"categories":$categories}"""),
        ) mention "$.rooms[0].categoryIds"

        val wrongTypes =
            """{"rooms":[{"id":"11111111-1111-4111-8111-000000000001","name":"R","active":"yes",""" +
                """"tagId":"x","categoryIds":"c"}],"categories":[]}"""
        val result = violations(LaunchDocumentKind.CATALOG_MENU, parse(wrongTypes))
        result mention "$.rooms[0].active"
        result mention "$.rooms[0].tagId"
        result mention "$.rooms[0].categoryIds"
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - tags need names of 1-50 characters`() {
        val tags = seed("catalog-tags")
        obj(tags["tagTypes"][0]).put("name", "t".repeat(51))
        obj(tags["tags"][0]).remove("name")
        obj(tags["tags"][1]).put("typeId", "nope")
        obj(tags["tags"][2]).put("iconUrl", "http://example.com/x.png")

        val result = violations(LaunchDocumentKind.CATALOG_TAGS, tags)

        result mention "$.tagTypes[0].name"
        result mention "$.tags[0].name"
        result mention "$.tags[1].typeId"
        result mention "$.tags[2].iconUrl"
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - model required fields and bounds`() {
        model { it.remove("name") } mention "$.models[0].name"
        model { it.put("name", "n".repeat(101)) } mention "$.models[0].name"
        model { it.put("version", 0) } mention "$.models[0].version"
        model { it.put("version", 2_147_483_648L) } mention "$.models[0].version"
        model { it.put("version", "1") } mention "$.models[0].version"
        model { it.remove("categoryId") } mention "$.models[0].categoryId"
        model { it.put("previewUrl", "https://other.example/api/v1/assets/66666666-6666-4666-8666-000000000301") } mention
            "$.models[0].previewUrl"
        model { it.remove("placement") } mention "$.models[0].placement"
        model { it.remove("dimensions") } mention "$.models[0].dimensions"
        model { it.remove("files") } mention "$.models[0].files"
        model { obj(it["files"]).removeAll() } mention "$.models[0].files"
    }

    @Test
    fun `ar-placement - Placement surface by model type - only floor wall and ceiling are accepted`() {
        model { obj(it["placement"]).put("surface", "table") } mention "$.models[0].placement.surface"
        model { obj(it["placement"]).remove("surface") } mention "$.models[0].placement.surface"
        model { obj(it["placement"]).put("surface", "wall") }.shouldBeEmpty()
        model { obj(it["placement"]).put("surface", "ceiling") }.shouldBeEmpty()
    }

    @Test
    fun `ar-placement - Item on item placement - holding flags are allowed only for floor`() {
        model { obj(it["placement"]).put("surface", "wall").put("canHoldItems", true) } mention "$.models[0].placement"
        model { obj(it["placement"]).put("canBePlacedOnItem", "true") } mention "$.models[0].placement.canBePlacedOnItem"
        model { obj(it["placement"]).put("surface", "floor").put("canHoldItems", true) }.shouldBeEmpty()
    }

    @Test
    fun `ar-placement - Models are shown at real-world scale - dimensions are positive and at most 20 metres`() {
        model { obj(it["dimensions"]).put("width", 0) } mention "$.models[0].dimensions.width"
        model { obj(it["dimensions"]).put("height", 20.01) } mention "$.models[0].dimensions.height"
        model { obj(it["dimensions"]).remove("depth") } mention "$.models[0].dimensions.depth"
        model { obj(it["dimensions"]).put("depth", "1") } mention "$.models[0].dimensions.depth"
        model { obj(it["dimensions"]).put("depth", 20) }.shouldBeEmpty()
    }

    @Test
    fun `model-catalog - Model is downloaded on first selection - file data must be complete and well formed`() {
        fun file(
            platform: String,
            change: (ObjectNode) -> Unit,
        ) = model { change(obj(it["files"][platform])) }

        file("ios") { it.put("format", "glb") } mention "$.models[0].files.ios.format"
        file("android") { it.put("format", "usdz") } mention "$.models[0].files.android.format"
        file("ios") { it.put("sizeBytes", 0) } mention "$.models[0].files.ios.sizeBytes"
        file("ios") { it.put("sizeBytes", 209_715_201L) } mention "$.models[0].files.ios.sizeBytes"
        file("ios") { it.put("sha256", "ABC") } mention "$.models[0].files.ios.sha256"
        file("ios") { it.put("sha256", "A".repeat(64)) } mention "$.models[0].files.ios.sha256"
        file("ios") { it.remove("url") } mention "$.models[0].files.ios.url"
        file("android") { it.put("url", "http://api.roomplannerar.invalid/api/v1/assets/66666666-6666-4666-8666-000000000002") } mention
            "$.models[0].files.android.url"
        file("android") { it.put("sizeBytes", 209_715_200L) }.shouldBeEmpty()
        model { obj(it["files"]).remove("android") }.shouldBeEmpty()
        model { obj(it["files"]).put("ios", "x") } mention "$.models[0].files.ios"
    }

    @Test
    fun `model-catalog - Catalog items without required data are hidden - tags of a model must exist and not repeat`() {
        model { it.putArray("tagIds").add("44444444-4444-4444-8444-0000000000aa") } mention "$.models[0].tagIds"
        model { it.putArray("tagIds").add("44444444-4444-4444-8444-000000000001").add("44444444-4444-4444-8444-000000000001") } mention
            "$.models[0].tagIds"
        model { model ->
            val array = model.putArray("tagIds")
            (1..21).forEach { array.add("44444444-4444-4444-8444-%012d".format(it)) }
        } mention "$.models[0].tagIds"
        model { it.putArray("tagIds").add(5) } mention "$.models[0].tagIds"
    }

    @Test
    fun `model-catalog - Catalog content comes from launch data - model ids are unique and the model list is limited to 1000`() {
        val doc = seed("catalog-models")
        obj(doc["models"][1]).put("id", doc["models"][0]["id"].asText())
        violations(LaunchDocumentKind.CATALOG_MODELS, doc) mention "$.models[1].id"

        val many = mapper.createObjectNode()
        val array = many.putArray("models")
        repeat(1001) { array.addObject().put("id", UUID.randomUUID().toString()) }
        violations(LaunchDocumentKind.CATALOG_MODELS, many) mention "$.models"
    }

    @Test
    fun `model-catalog - Catalog content comes from launch data - file URLs must be asset links of the configured HTTPS host`() {
        val models = seed("catalog-models")

        LaunchDocumentValidator("", mapper).validate(LaunchDocumentKind.CATALOG_MODELS, models, ReferenceData(tagIds)).isNotEmpty() shouldBe
            true
        LaunchDocumentValidator("http://api.roomplannerar.invalid", mapper)
            .validate(LaunchDocumentKind.CATALOG_MODELS, models, ReferenceData(tagIds))
            .isNotEmpty() shouldBe true
        val asset = "66666666-6666-4666-8666-000000000301"
        listOf(
            "$ASSET_BASE/api/v1/assets/$asset?x=1",
            "$ASSET_BASE/api/v1/assets/$asset#f",
            "https://user@api.roomplannerar.invalid/api/v1/assets/$asset",
            "https://api.roomplannerar.invalid:8443/api/v1/assets/$asset",
            "$ASSET_BASE/api/v1/assets/not-a-uuid",
            "$ASSET_BASE/api/v1/assets/../$asset",
            "$ASSET_BASE/other/$asset",
            "$ASSET_BASE/api/v1/assets/66666666-6666-4666-8666-00000000030\u0431",
            "$ASSET_BASE/api/v1/assets/$asset/" + "a".repeat(512),
            "ftp://api.roomplannerar.invalid/api/v1/assets/$asset",
            "not a url",
        ).forEach { url -> model { it.put("previewUrl", url) } mention "$.models[0].previewUrl" }
        model { it.put("previewUrl", "https://API.roomplannerar.invalid/api/v1/assets/$asset") }.shouldBeEmpty()
    }

    // --- user-guide ---

    @Test
    fun `user-guide - Guide menu sections - topics need title known section position video and valid platforms`() {
        topic { it.remove("title") } mention "$.topics[0].title"
        topic { it.put("title", "t".repeat(121)) } mention "$.topics[0].title"
        topic { it.put("section", "tours") } mention "$.topics[0].section"
        topic { it.remove("section") } mention "$.topics[0].section"
        topic { it.put("position", -1) } mention "$.topics[0].position"
        topic { it.put("position", 10_001) } mention "$.topics[0].position"
        topic { it.remove("videoUrl") } mention "$.topics[0].videoUrl"
        topic { it.put("iconUrl", "javascript:alert(1)") } mention "$.topics[0].iconUrl"
        topic { it.putArray("platforms") } mention "$.topics[0].platforms"
        topic { it.putArray("platforms").add("ios").add("ios") } mention "$.topics[0].platforms"
        topic { it.putArray("platforms").add("web") } mention "$.topics[0].platforms"
        topic {
            it
                .putArray("platforms")
                .add("ios")
                .add("android")
                .add("ios")
        } mention "$.topics[0].platforms"
        topic { it.put("platforms", "ios") } mention "$.topics[0].platforms"
        topic { it.putArray("platforms").add("ios").add("android") }.shouldBeEmpty()
        topic { it.put("position", 10_000) }.shouldBeEmpty()
    }

    @Test
    fun `user-guide - Guide menu sections - the contract example with invalid topics is rejected as a whole document`() {
        val example = mapper.readTree(File("../contracts/examples/guide.json").readText())["value"]
        val adapted = parse(example.toString().replace("https://api.roomplannerar.invalid", ASSET_BASE))

        val result = violations(LaunchDocumentKind.GUIDE, adapted)

        result mention "$.topics[4].title"
        result mention "$.topics[5].section"
    }

    @Test
    fun `user-guide - Guide menu sections - guide is limited to 200 topics`() {
        val doc = mapper.createObjectNode()
        val array = doc.putArray("topics")
        repeat(201) { array.addObject().put("id", UUID.randomUUID().toString()) }

        violations(LaunchDocumentKind.GUIDE, doc) shouldContain "$.topics: at most 200 items"
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - tag ids of the tags document feed the model reference check`() {
        CatalogTagsRules.tagIds(null).shouldBeEmpty()
        CatalogTagsRules
            .tagIds(parse("""{"tags":[{"id":"44444444-4444-4444-8444-000000000001"},{"id":"bad"},{"id":5},{}]}"""))
            .map { it.toString() } shouldBe listOf("44444444-4444-4444-8444-000000000001")
        CatalogTagsRules.tagIds(parse("""{"tags":"x"}""")).shouldBeEmpty()
    }
}
