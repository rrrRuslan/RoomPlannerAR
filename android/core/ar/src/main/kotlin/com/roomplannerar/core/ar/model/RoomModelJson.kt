@file:Suppress("TooManyFunctions") // A reader and a writer for each type.

package com.roomplannerar.core.ar.model

import com.roomplannerar.core.ar.modelfile.DamagedModelException
import com.roomplannerar.core.ar.modelfile.child
import com.roomplannerar.core.ar.modelfile.strictJson
import com.roomplannerar.core.ar.modelfile.text
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream

/** The scan cannot be opened. Keep its file: another version of the app may read it. */
class RoomModelException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** `contracts/room-model.schema.json`. Call it off the main thread. */
object RoomModelJson {
    const val MAX_BYTES = 1024 * 1024
    internal const val VERSION = 1

    /** UTF-8. Cannot be larger than [MAX_BYTES]: a full model has about 200 KB. */
    fun write(model: RoomModel): ByteArray = model.toJson().toString().toByteArray()

    /**
     * Stops at [MAX_BYTES] and does not close [input].
     *
     * @throws RoomModelException not a room model, or one of a newer version
     * @throws IOException [input] cannot be read
     */
    fun read(input: InputStream): RoomModel {
        val bytes = input.readAtMost(MAX_BYTES + 1)
        if (bytes.size > MAX_BYTES) throw RoomModelException("The file is larger than $MAX_BYTES bytes")
        return try {
            strictJson(String(bytes, Charsets.UTF_8)).toRoomModel()
        } catch (failure: DamagedModelException) {
            damaged(failure)
        } catch (failure: IllegalArgumentException) {
            damaged(failure)
        }
    }

    private fun damaged(cause: Exception): Nothing = throw RoomModelException("Not a room model", cause)

    private fun JSONObject.toRoomModel(): RoomModel {
        val version = number("schemaVersion")
        if (version != VERSION.toDouble()) throw RoomModelException("Version $version, the app knows $VERSION")
        requireOnly("schemaVersion", "scanMode", "walls", "openings", "objects", "floorOutline")
        return RoomModel(
            scanMode = scanModes.byName(text("scanMode")),
            walls = items("walls") { it.toWall() },
            openings = items("openings") { it.toOpening() },
            objects = items("objects") { it.toRoomObject() },
            floorOutline = if (has("floorOutline")) items("floorOutline") { it.toPoint() } else null,
        )
    }
}

private val scanModes = mapOf(ScanMode.AUTOMATIC to "automatic", ScanMode.GUIDED to "guided")
private val openingTypes =
    mapOf(OpeningType.DOOR to "door", OpeningType.WINDOW to "window", OpeningType.OPENING to "opening")
private val categories =
    RoomObjectCategory.entries.associateWith {
        if (it == RoomObjectCategory.WASHER_DRYER) "washerDryer" else it.name.lowercase()
    }

private fun <T> Map<T, String>.byName(name: String): T =
    entries.firstOrNull { it.value == name }?.key ?: throw IllegalArgumentException("An unknown value")

private fun InputStream.readAtMost(count: Int): ByteArray {
    val buffer = ByteArray(count)
    var size = 0
    while (size < count) {
        val read = read(buffer, size, count - size)
        if (read < 0) break
        size += read
    }
    return buffer.copyOf(size)
}

// Reading.

private fun JSONObject.toWall(): Wall {
    requireOnly("id", "start", "end", "height", "thickness")
    return Wall(text("id"), child("start").toPoint(), child("end").toPoint(), number("height"), optional("thickness"))
}

private fun JSONObject.toOpening(): Opening {
    requireOnly("id", "wallId", "type", "offset", "width", "height", "sillHeight")
    val type = openingTypes.byName(text("type"))
    return Opening(
        id = text("id"),
        wallId = text("wallId"),
        type = type,
        offsetMeters = number("offset"),
        widthMeters = number("width"),
        heightMeters = optional("height"),
        sillHeightMeters = if (type == OpeningType.WINDOW) number("sillHeight") else optional("sillHeight") ?: 0.0,
    )
}

private fun JSONObject.toRoomObject(): RoomObject {
    requireOnly("id", "category", "position", "rotation", "width", "depth", "height")
    return RoomObject(
        id = text("id"),
        category = categories.byName(text("category")),
        position = child("position").toPoint(),
        rotationRadians = number("rotation"),
        widthMeters = number("width"),
        depthMeters = number("depth"),
        heightMeters = number("height"),
    )
}

private fun JSONObject.toPoint(): FloorPoint {
    requireOnly("x", "z")
    return FloorPoint(number("x"), number("z"))
}

private fun JSONObject.requireOnly(vararg names: String) =
    require(keys().asSequence().all { it in names }) { "An unknown field" }

/** Without the negative zero, which is not equal to zero and would open the outline. */
private fun JSONObject.number(name: String): Double =
    requireNotNull(opt(name) as? Number) { "$name is not a number" }.toDouble() + 0.0

private fun JSONObject.optional(name: String): Double? = if (has(name)) number(name) else null

/** The limit goes before the reading of the items. */
private fun <T> JSONObject.items(
    name: String,
    read: (JSONObject) -> T,
): List<T> {
    val array = requireNotNull(opt(name) as? JSONArray) { "$name is not a list" }
    require(array.length() <= RoomModel.MAX_ITEMS) { "$name is too long" }
    return List(array.length()) { read(requireNotNull(array.optJSONObject(it)) { "$name has a wrong item" }) }
}

// Writing.

private fun RoomModel.toJson() =
    JSONObject()
        .put("schemaVersion", RoomModelJson.VERSION)
        .put("scanMode", scanModes.getValue(scanMode))
        .put("walls", walls.toArray { it.toJson() })
        .put("openings", openings.toArray { it.toJson() })
        .put("objects", objects.toArray { it.toJson() })
        .putOpt("floorOutline", floorOutline?.toArray { it.toJson() })

private fun Wall.toJson() =
    JSONObject()
        .put("id", id)
        .put("start", start.toJson())
        .put("end", end.toJson())
        .put("height", heightMeters)
        .putOpt("thickness", thicknessMeters)

private fun Opening.toJson() =
    JSONObject()
        .put("id", id)
        .put("wallId", wallId)
        .put("type", openingTypes.getValue(type))
        .put("offset", offsetMeters)
        .put("width", widthMeters)
        .putOpt("height", heightMeters)
        .putOpt("sillHeight", sillHeightMeters.takeIf { type == OpeningType.WINDOW || it > 0 })

private fun RoomObject.toJson() =
    JSONObject()
        .put("id", id)
        .put("category", categories.getValue(category))
        .put("position", position.toJson())
        .put("rotation", rotationRadians)
        .put("width", widthMeters)
        .put("depth", depthMeters)
        .put("height", heightMeters)

private fun FloorPoint.toJson() = JSONObject().put("x", x).put("z", z)

private fun <T> List<T>.toArray(item: (T) -> JSONObject) = JSONArray(map(item))
