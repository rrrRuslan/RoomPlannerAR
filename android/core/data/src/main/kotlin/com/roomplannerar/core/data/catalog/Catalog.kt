package com.roomplannerar.core.data.catalog

/** The catalog as it is shown: items that may not be shown are already dropped, the order is the display order. */
data class Catalog(
    /** Available rooms first, data order inside both groups. */
    val rooms: List<CatalogRoom>,
    /** Types with at least one shown tag; empty means there is no filter. */
    val tagTypes: List<CatalogTagType>,
) {
    /** `model-catalog`, "Catalog availability states": nothing to choose from. */
    val isEmpty: Boolean
        get() = rooms.none { it.available } || rooms.all { room -> room.categories.all { it.models.isEmpty() } }

    /** The remembered room while it is available, otherwise the first available one ("Room selection"). */
    fun selectedRoom(rememberedId: String?): CatalogRoom? =
        rooms.firstOrNull { it.available && it.id == rememberedId } ?: rooms.firstOrNull { it.available }

    fun pictureUrls(): Set<String> =
        buildSet {
            rooms.forEach { room ->
                listOfNotNull(room.posterUrl, room.iconUrl).forEach(::add)
                room.categories.forEach { category ->
                    category.posterUrl?.let(::add)
                    category.models.forEach { model -> model.previewUrl?.let(::add) }
                }
            }
            tagTypes.forEach { type -> type.tags.forEach { tag -> tag.iconUrl?.let(::add) } }
        }

    /** The category if it can be opened now, null when it is gone or "Coming soon". */
    fun openableCategory(categoryId: String): CatalogCategory? =
        rooms
            .filter { it.available }
            .flatMap { it.categories }
            .firstOrNull { it.id == categoryId && !it.comingSoon }
}

data class CatalogRoom(
    val id: String,
    val name: String,
    val posterUrl: String?,
    val iconUrl: String?,
    /** False: shown locked as "Coming soon". */
    val available: Boolean,
    val tagId: String?,
    val categories: List<CatalogCategory>,
)

data class CatalogCategory(
    val id: String,
    val name: String,
    val posterUrl: String?,
    val active: Boolean,
    val models: List<CatalogModel>,
) {
    val comingSoon: Boolean get() = !active || models.isEmpty()
}

data class CatalogModel(
    val id: String,
    val name: String,
    val version: Long,
    val categoryId: String,
    val tagIds: Set<String>,
    val previewUrl: String?,
    val placement: Placement,
    val file: ModelFileSpec,
)

enum class Surface { Floor, Wall, Ceiling }

/** Placement attributes for `ar-placement`. */
data class Placement(
    val surface: Surface,
    val canHoldItems: Boolean,
    val canBePlacedOnItem: Boolean,
)

/** The Android file of one model version and what it is checked against. */
data class ModelFileSpec(
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class CatalogTagType(
    val id: String,
    val name: String,
    val isRoom: Boolean,
    val tags: List<CatalogTag>,
)

data class CatalogTag(
    val id: String,
    val name: String,
    val typeId: String,
    val iconUrl: String?,
    /** The tag of rooms that are all unavailable: shown with a lock, never selected. */
    val locked: Boolean,
)
