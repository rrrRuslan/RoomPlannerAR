@file:Suppress("TooManyFunctions") // One small reader for each type.

package com.roomplannerar.core.ar.modelfile

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.StringReader

/** The catalog has 6 levels. `org.json` calls itself for every level and would run out of stack. */
private const val MAX_DEPTH = 32

/**
 * `org.json` alone also takes what is not JSON, and reads it differently from the engine: 010 is 8 for it and 10 for
 * the engine. So the syntax goes through the strict reader first.
 */
internal fun strictJson(text: String): JSONObject =
    try {
        checkSyntax(JsonReader(StringReader(text)))
        JSONObject(text)
    } catch (failure: IOException) {
        throw DamagedModelException("JSON", failure)
    } catch (failure: NumberFormatException) {
        // The reader on a wrong \u.
        throw DamagedModelException("JSON", failure)
    } catch (failure: JSONException) {
        throw DamagedModelException("JSON", failure)
    }

private fun checkSyntax(reader: JsonReader) {
    var depth = 0
    while (true) {
        when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> reader.beginObject().also { depth++ }
            JsonToken.BEGIN_ARRAY -> reader.beginArray().also { depth++ }
            JsonToken.END_OBJECT -> reader.endObject().also { depth-- }
            JsonToken.END_ARRAY -> reader.endArray().also { depth-- }
            JsonToken.NAME -> reader.nextName()
            JsonToken.END_DOCUMENT -> return
            else -> reader.skipValue()
        }
        need(depth <= MAX_DEPTH) { "JSON depth" }
    }
}

/** A whole number from 0: every offset, length, count, index and code of glTF is one. */
internal fun JSONObject.whole(name: String): Long = whole(opt(name), name)

internal fun JSONObject.whole(
    name: String,
    default: Long,
): Long = if (has(name)) whole(name) else default

internal fun JSONObject.index(name: String): Int = index(opt(name), name)

internal fun JSONObject.text(name: String): String = opt(name) as? String ?: wrong(name)

internal fun JSONObject.child(name: String): JSONObject = opt(name) as? JSONObject ?: wrong(name)

/** Empty when there is no such list. */
internal fun JSONObject.children(name: String): List<JSONObject> = list(name) { it as? JSONObject ?: wrong(name) }

internal fun JSONObject.indices(name: String): List<Int> = list(name) { index(it, name) }

internal fun JSONObject.numbers(name: String): List<Double> =
    list(name) { (it as? Number ?: wrong(name)).toDouble() }

private fun <T> JSONObject.list(
    name: String,
    item: (Any?) -> T,
): List<T> {
    if (!has(name)) return listOf()
    val array = opt(name) as? JSONArray ?: wrong(name)
    return List(array.length()) { item(array.opt(it)) }
}

/** What does not fit in a Long is a Double here. */
private fun whole(
    value: Any?,
    name: String,
): Long {
    val number = if (value is Int || value is Long) (value as Number).toLong() else wrong(name)
    need(number >= 0) { name }
    return number
}

private fun index(
    value: Any?,
    name: String,
): Int = whole(value, name).also { need(it <= Int.MAX_VALUE) { name } }.toInt()

private fun wrong(name: String): Nothing = throw DamagedModelException("$name is missing or of a wrong type")
