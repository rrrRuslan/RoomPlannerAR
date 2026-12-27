package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.generated.infrastructure.Serializer
import com.roomplannerar.core.network.generated.model.CatalogMenu
import com.roomplannerar.core.network.generated.model.CatalogModels
import com.roomplannerar.core.network.generated.model.CatalogTags
import com.roomplannerar.core.network.generated.model.Room
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.roomplannerar.core.network.generated.model.CatalogModel as ModelDto

/**
 * The rule of `HttpsUrl` in the contract: an absolute ASCII https URL of at most 512 characters on the API host.
 * A URL that breaks it counts as absent. With a cleartext API origin (the local backend of debug builds) the host
 * of the published files is not known, so only the scheme and the form are checked.
 */
internal class AssetUrlRule(
    origin: ApiOrigin,
) {
    private val api = origin.value.toHttpUrlOrNull()?.takeIf { it.isHttps }

    @Suppress("ReturnCount")
    fun accept(url: String?): String? {
        if (url == null || url.length > MAX_URL_LENGTH || url.any { it.code !in PRINTABLE }) return null
        val parsed = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return null
        return url.takeIf { api == null || (parsed.host == api.host && parsed.port == api.port) }
    }

    private companion object {
        const val MAX_URL_LENGTH = 512
        val PRINTABLE = 0x21..0x7E
    }
}

/**
 * Turns the launch documents into the catalog and drops the items that may not be shown ("Catalog items without
 * required data are hidden" and the import rules of the contract). The documents already passed the structure
 * check of the launch loader.
 */
internal class CatalogParser(
    private val urls: AssetUrlRule,
) {
    /** Null when `menu` or `models` cannot be read; an unreadable or missing `tags` only removes the filter. */
    @Suppress("ReturnCount")
    fun parse(
        menu: ByteArray,
        models: ByteArray,
        tags: ByteArray?,
    ): Catalog? {
        val menuDocument = decode<CatalogMenu>(menu) ?: return null
        val modelDocument = decode<CatalogModels>(models) ?: return null
        val shownModels =
            modelDocument.models
                .mapNotNull(::model)
                .distinctBy { it.id }
                .groupBy { it.categoryId }
        val categories =
            menuDocument.categories
                .mapNotNull { dto ->
                    val name = dto.name.shownName(NAME_LENGTH) ?: return@mapNotNull null
                    val id = dto.id.toString()
                    CatalogCategory(
                        id = id,
                        name = name,
                        posterUrl = urls.accept(dto.posterUrl),
                        active = dto.active == true,
                        models = shownModels[id].orEmpty(),
                    )
                }.distinctBy { it.id }
                .associateBy { it.id }
        val rooms = menuDocument.rooms.mapNotNull { room(it, categories) }.distinctBy { it.id }
        return Catalog(
            rooms = rooms.sortedByDescending { it.available }, // stable: the data order stays inside a group
            tagTypes = tagTypes(tags?.let { decode<CatalogTags>(it) }, menuDocument.rooms),
        )
    }

    private inline fun <reified T> decode(body: ByteArray): T? =
        try {
            Serializer.kotlinxSerializationJson.decodeFromString<T>(body.decodeToString())
        } catch (
            @Suppress("SwallowedException") failure: IllegalArgumentException, // includes SerializationException
        ) {
            null
        }

    private fun room(
        dto: Room,
        categories: Map<String, CatalogCategory>,
    ): CatalogRoom? {
        val name = dto.name.shownName(NAME_LENGTH) ?: return null
        return CatalogRoom(
            id = dto.id.toString(),
            name = name,
            posterUrl = urls.accept(dto.posterUrl),
            iconUrl = urls.accept(dto.iconUrl),
            available = dto.active == true,
            tagId = dto.tagId?.toString(),
            categories =
                dto.categoryIds
                    .orEmpty()
                    .distinct()
                    .mapNotNull { categories[it.toString()] },
        )
    }

    @Suppress("ReturnCount")
    private fun model(dto: ModelDto): CatalogModel? {
        val name = dto.name.shownName(NAME_LENGTH) ?: return null
        val version = dto.version?.takeIf { it in 1..Int.MAX_VALUE } ?: return null
        val categoryId = dto.categoryId?.toString() ?: return null
        val surface = dto.placement?.surface?.let { SURFACES[it] } ?: return null
        val floor = surface == Surface.Floor // the flags exist only for floor models (import rules)
        val file = dto.files?.android ?: return null
        val url = urls.accept(file.url) ?: return null
        val size = file.sizeBytes?.takeIf { it in 1..MAX_FILE_BYTES } ?: return null
        val sha256 = file.sha256?.takeIf { SHA256.matches(it) } ?: return null
        return CatalogModel(
            id = dto.id.toString(),
            name = name,
            version = version,
            categoryId = categoryId,
            tagIds = dto.tagIds.orEmpty().mapTo(LinkedHashSet()) { it.toString() },
            previewUrl = urls.accept(dto.previewUrl),
            placement =
                Placement(
                    surface = surface,
                    canHoldItems = floor && dto.placement?.canHoldItems == true,
                    canBePlacedOnItem = floor && dto.placement?.canBePlacedOnItem == true,
                ),
            file = ModelFileSpec(url, size, sha256),
        )
    }

    private fun tagTypes(
        document: CatalogTags?,
        rooms: List<Room>,
    ): List<CatalogTagType> {
        if (document == null) return emptyList()
        val open = rooms.filter { it.active == true }.mapNotNullTo(HashSet()) { it.tagId?.toString() }
        val locked = rooms.mapNotNullTo(HashSet()) { it.tagId?.toString() } - open
        val roomTypes = document.tagTypes.filter { it.isRoom == true }.mapTo(HashSet()) { it.id.toString() }
        val tags =
            document.tags
                .mapNotNull { dto ->
                    val name = dto.name.shownName(TAG_NAME_LENGTH) ?: return@mapNotNull null
                    val typeId = dto.typeId?.toString() ?: return@mapNotNull null
                    val id = dto.id.toString()
                    CatalogTag(id, name, typeId, urls.accept(dto.iconUrl), locked = typeId in roomTypes && id in locked)
                }.distinctBy { it.id }
                .groupBy { it.typeId }
        return document.tagTypes
            .mapNotNull { dto ->
                val name = dto.name.shownName(TAG_NAME_LENGTH) ?: return@mapNotNull null
                val id = dto.id.toString()
                val own = tags[id] ?: return@mapNotNull null
                CatalogTagType(id, name, dto.isRoom == true, own)
            }.distinctBy { it.id }
    }

    private fun String?.shownName(maxLength: Int): String? =
        this?.takeIf { it.isNotBlank() && it.codePointCount(0, it.length) <= maxLength }

    private companion object {
        const val NAME_LENGTH = 100
        const val TAG_NAME_LENGTH = 50
        const val MAX_FILE_BYTES = 200L * 1024 * 1024
        val SHA256 = Regex("^[0-9a-f]{64}$")
        val SURFACES = mapOf("floor" to Surface.Floor, "wall" to Surface.Wall, "ceiling" to Surface.Ceiling)
    }
}
