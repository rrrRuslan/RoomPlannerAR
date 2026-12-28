package com.roomplannerar.backend.feature.assets

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import com.roomplannerar.backend.feature.launch.NO_RATE_LIMIT
import org.springframework.test.context.DynamicPropertyRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** Маленький готовий файл каталогу; `assetId` бекенд не обчислює, тож тут довільні UUID. */
class FixtureFile(
    val assetId: String,
    val bytes: ByteArray,
    val extension: String,
    val contentType: String,
) {
    val sha256: String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    val fileName = "$sha256.$extension"
    val path = "/api/v1/assets/$assetId"
    val url = "{{assetBaseUrl}}$path"

    fun assetFile() = AssetFile(fileName, contentType, bytes.size.toLong(), sha256)

    val entry = mapOf("file" to fileName, "contentType" to contentType, "sizeBytes" to bytes.size, "sha256" to sha256)
}

private fun bytes(
    seed: Int,
    size: Int,
) = ByteArray(size) { ((it * seed + seed) % 251).toByte() }

private fun file(
    number: Int,
    size: Int,
    extension: String,
    contentType: String,
) = FixtureFile("00000000-0000-5000-8000-%012d".format(number), bytes(number + 1, size), extension, contentType)

/** Каталог з однією кімнатою, категорією, тегом і моделлю в тимчасовому каталозі: JSON і самі файли. */
class CatalogFixture {
    private val root: Path = Files.createTempDirectory("catalog fixture")
    val catalogDir: Path = Files.createDirectory(root.resolve("catalog"))
    val assetsDir: Path = Files.createDirectory(root.resolve("assets"))
    private val mapper = ObjectMapper()

    val glb = file(1, 1000, "glb", "model/gltf-binary")
    val usdz = file(2, 700, "usdz", "model/vnd.usdz+zip")
    val preview = file(3, 90, "png", "image/png")
    val poster = file(4, 120, "jpg", "image/jpeg")
    val icon = file(5, 40, "png", "image/png")

    /** Є в `assets.json` і на диску, але жоден документ на нього не посилається (прибрана модель). */
    val removed = file(6, 50, "glb", "model/gltf-binary")
    val glbVersion2 = file(7, 1200, "glb", "model/gltf-binary")

    val video = file(8, 5000, "mp4", "video/mp4")
    val guideIcon = file(9, 60, "png", "image/png")

    private val published = listOf(glb, usdz, preview, poster, icon, removed, video, guideIcon)

    fun reset(
        modelVersion: Int = 1,
        android: FixtureFile = glb,
        entries: Map<String, Any> = emptyMap(),
    ) {
        Files.deleteIfExists(catalogDir.resolve("guide.json"))
        Files.list(assetsDir).use { files -> files.forEach(Files::delete) }
        (published + android).forEach(::store)
        write("catalog-menu", mapOf("rooms" to listOf(room()), "categories" to listOf(category())))
        write("catalog-tags", tags())
        write("catalog-models", mapOf("models" to listOf(model(modelVersion, android))))
        val assets = (published + android).associate { it.assetId to it.entry as Any } + entries
        write("assets", mapOf("assets" to assets))
    }

    /** Валідний каталог без жодної кімнати, тегу й моделі. */
    fun empty() {
        write("catalog-menu", mapOf("rooms" to emptyList<Any>(), "categories" to emptyList<Any>()))
        write("catalog-tags", mapOf("tagTypes" to emptyList<Any>(), "tags" to emptyList<Any>()))
        write("catalog-models", mapOf("models" to emptyList<Any>()))
        write("assets", mapOf("assets" to emptyMap<String, Any>()))
    }

    /** `guide.json` з двома темами: спільною в `designs` і лише для iOS у `scans`. */
    fun guide(title: String = "Creating the First Session") {
        val first =
            mapOf(
                "id" to "60000000-0000-4000-8000-000000000001",
                "section" to "designs",
                "position" to 0,
                "title" to title,
                "iconUrl" to guideIcon.url,
                "videoUrl" to video.url,
            )
        val second =
            mapOf(
                "id" to "60000000-0000-4000-8000-000000000002",
                "section" to "scans",
                "position" to 0,
                "title" to "Start & Scan the Room",
                "videoUrl" to video.url,
                "platforms" to listOf("ios"),
            )
        write("guide", mapOf("topics" to listOf(first, second)))
    }

    fun writeRaw(
        name: String,
        text: String,
    ) {
        Files.writeString(catalogDir.resolve("$name.json"), text)
    }

    fun store(file: FixtureFile) {
        Files.write(assetsDir.resolve(file.fileName), file.bytes)
    }

    fun delete(file: FixtureFile) {
        Files.delete(assetsDir.resolve(file.fileName))
    }

    /** Замінює файл символічним посиланням на такий самий файл поза `ASSETS_DIR`. */
    fun replaceWithSymlink(file: FixtureFile) {
        val outside = Files.write(root.resolve("outside-${file.fileName}"), file.bytes)
        Files.deleteIfExists(assetsDir.resolve(file.fileName))
        Files.createSymbolicLink(assetsDir.resolve(file.fileName), outside)
    }

    fun register(registry: DynamicPropertyRegistry) {
        val (name, value) = NO_RATE_LIMIT.split('=')
        registry.add(name) { value }
        registry.add("api.rate-limit.assets-max-requests") { value }
        registry.add("launch.public-base-url") { ASSET_BASE }
        registry.add("launch.assets-dir") { assetsDir.toString() }
        registry.add("launch.catalog-location") { catalogDir.toUri().toString() }
        registry.add("launch.refresh-interval") { "PT1H" }
    }

    private fun write(
        name: String,
        content: Any,
    ) {
        Files.write(catalogDir.resolve("$name.json"), mapper.writeValueAsBytes(content))
    }

    private fun room() =
        mapOf(
            "id" to ROOM_ID,
            "name" to "Kitchen",
            "active" to true,
            "tagId" to TAG_ID,
            "categoryIds" to listOf(CATEGORY_ID),
            "posterUrl" to poster.url,
            "iconUrl" to icon.url,
        )

    private fun category() = mapOf("id" to CATEGORY_ID, "name" to "Chairs", "active" to true)

    private fun tags() =
        mapOf(
            "tagTypes" to listOf(mapOf("id" to TAG_TYPE_ID, "name" to "Room", "isRoom" to true)),
            "tags" to listOf(mapOf("id" to TAG_ID, "name" to "kitchen", "typeId" to TAG_TYPE_ID, "iconUrl" to icon.url)),
        )

    private fun model(
        version: Int,
        android: FixtureFile,
    ) = mapOf(
        "id" to MODEL_ID,
        "name" to "Oslo chair",
        "version" to version,
        "categoryId" to CATEGORY_ID,
        "tagIds" to listOf(TAG_ID),
        "previewUrl" to preview.url,
        "placement" to mapOf("surface" to "floor", "canHoldItems" to false, "canBePlacedOnItem" to false),
        "dimensions" to mapOf("width" to 0.5, "height" to 0.9, "depth" to 0.5),
        "files" to mapOf("ios" to modelFile(usdz, "usdz"), "android" to modelFile(android, "glb")),
    )

    private fun modelFile(
        file: FixtureFile,
        format: String,
    ) = mapOf("url" to file.url, "format" to format, "sizeBytes" to file.bytes.size, "sha256" to file.sha256)

    private companion object {
        const val ROOM_ID = "10000000-0000-4000-8000-000000000001"
        const val CATEGORY_ID = "20000000-0000-4000-8000-000000000001"
        const val TAG_TYPE_ID = "30000000-0000-4000-8000-000000000001"
        const val TAG_ID = "40000000-0000-4000-8000-000000000001"
        const val MODEL_ID = "50000000-0000-4000-8000-000000000001"
    }
}
