package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.coroutines.flow.MutableStateFlow

internal fun uuid(number: Int) = "00000000-0000-4000-8000-%012d".format(java.util.Locale.ROOT, number)

internal val KITCHEN = uuid(1)
internal val BEDROOM = uuid(2)
internal val OFFICE = uuid(3)
internal val CHAIRS = uuid(11)
internal val TABLES = uuid(12)
internal val ISLANDS = uuid(13)
internal val SOFAS = uuid(14)
internal val ROOM_TYPE = uuid(21)
internal val MATERIAL_TYPE = uuid(22)
internal val COLOR_TYPE = uuid(23)
internal val TAG_KITCHEN = uuid(31)
internal val TAG_OFFICE = uuid(32)
internal val TAG_BEDROOM = uuid(33)
internal val LEATHER = uuid(41)
internal val WOOD = uuid(42)
internal val BLACK = uuid(51)
internal val WHITE = uuid(52)
internal val GREY = uuid(53)

internal const val HOST = "https://api.test"

private fun quoted(value: String) = "\"$value\""

private fun ids(values: List<String>) = values.joinToString(",", "[", "]") { quoted(it) }

internal fun roomJson(
    id: String,
    name: String?,
    active: Boolean = true,
    tagId: String? = null,
    categories: List<String> = emptyList(),
): String =
    listOfNotNull(
        "\"id\":${quoted(id)}",
        name?.let { "\"name\":${quoted(it)}" },
        "\"active\":$active",
        tagId?.let { "\"tagId\":${quoted(it)}" },
        "\"categoryIds\":${ids(categories)}",
    ).joinToString(",", "{", "}")

internal fun categoryJson(
    id: String,
    name: String,
    active: Boolean = true,
) = """{"id":"$id","name":"$name","active":$active}"""

internal fun menuJson(
    vararg rooms: String,
    categories: List<String> =
        listOf(
            categoryJson(CHAIRS, "Chairs"),
            categoryJson(TABLES, "Tables"),
            categoryJson(ISLANDS, "Islands", active = false),
            categoryJson(SOFAS, "Sofas"),
        ),
): String = """{"rooms":[${rooms.joinToString(",")}],"categories":[${categories.joinToString(",")}]}"""

internal val defaultRooms =
    arrayOf(
        roomJson(OFFICE, "Home office", active = false, tagId = TAG_OFFICE, categories = listOf(CHAIRS)),
        roomJson(KITCHEN, "Kitchen", tagId = TAG_KITCHEN, categories = listOf(CHAIRS, TABLES, ISLANDS, SOFAS)),
        roomJson(BEDROOM, "Bedroom", tagId = TAG_BEDROOM, categories = listOf(SOFAS)),
    )

internal val defaultMenu = menuJson(*defaultRooms)

internal const val SHA = "0000000000000000000000000000000000000000000000000000000000000000"

@Suppress("StringShouldBeRawString")
internal fun fileJson(
    url: String = "$HOST/api/v1/assets/1",
    size: Long = 10,
    sha: String = SHA,
) = """{"url":"$url","format":"glb","sizeBytes":$size,"sha256":"$sha"}"""

@Suppress("LongParameterList", "StringShouldBeRawString")
internal fun modelJson(
    number: Int,
    name: String? = "Model $number",
    category: String = CHAIRS,
    tags: List<String> = emptyList(),
    android: String? = fileJson(),
    version: Long = 1,
    surface: String = "floor",
): String =
    listOfNotNull(
        "\"id\":${quoted(uuid(number))}",
        name?.let { "\"name\":${quoted(it)}" },
        "\"version\":$version",
        "\"categoryId\":${quoted(category)}",
        "\"tagIds\":${ids(tags)}",
        "\"placement\":{\"surface\":${quoted(surface)}}",
        "\"files\":{\"ios\":${fileJson("$HOST/ios.usdz")}${android?.let { ",\"android\":$it" }.orEmpty()}}",
    ).joinToString(",", "{", "}")

internal fun modelsJson(vararg models: String) = """{"models":[${models.joinToString(",")}]}"""

internal val defaultTags: String =
    run {
        fun type(
            id: String,
            name: String,
            isRoom: Boolean = false,
        ) = """{"id":"$id","name":"$name","isRoom":$isRoom}"""

        fun tag(
            id: String,
            name: String,
            type: String,
        ) = """{"id":"$id","name":"$name","typeId":"$type"}"""

        val types =
            listOf(type(ROOM_TYPE, "Room", isRoom = true), type(MATERIAL_TYPE, "Material"), type(COLOR_TYPE, "Color"))
        val tags =
            listOf(
                tag(TAG_KITCHEN, "kitchen", ROOM_TYPE),
                tag(TAG_OFFICE, "home office", ROOM_TYPE),
                tag(TAG_BEDROOM, "bedroom", ROOM_TYPE),
                tag(LEATHER, "leather", MATERIAL_TYPE),
                tag(WOOD, "wood", MATERIAL_TYPE),
                tag(BLACK, "black", COLOR_TYPE),
                tag(WHITE, "white", COLOR_TYPE),
                tag(GREY, "grey", COLOR_TYPE),
            )
        """{"tagTypes":${types.joinToString(",", "[", "]")},"tags":${tags.joinToString(",", "[", "]")}}"""
    }

internal fun snapshotOf(
    menu: String? = defaultMenu,
    models: String? = modelsJson(modelJson(101)),
    tags: String? = defaultTags,
    failure: PartFailure? = null,
    fresh: Boolean = true,
): LaunchSnapshot =
    LaunchSnapshot(
        mapOf(LaunchPart.Menu to menu, LaunchPart.Models to models, LaunchPart.Tags to tags)
            .mapValues { (_, body) ->
                PartSlot(body?.toByteArray(), null, fresh && body != null, if (body == null) failure else null)
            },
    )

internal class FakeLaunchData(
    initial: LaunchSnapshot?,
) : LaunchData {
    override val snapshot = MutableStateFlow(initial)
    override val attemptActive = MutableStateFlow(false)
    var refreshCount = 0
    var onRefresh: suspend () -> LaunchSnapshot = { snapshot.value!! }

    override suspend fun refresh(): LaunchSnapshot {
        refreshCount++
        return onRefresh()
    }
}

internal class MemorySelection(
    var value: String? = null,
) : RoomSelectionStore {
    override fun read() = value

    override fun write(roomId: String) {
        value = roomId
    }
}
