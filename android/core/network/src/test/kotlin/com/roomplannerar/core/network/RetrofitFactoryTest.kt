package com.roomplannerar.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RetrofitFactoryTest {
    @Serializable
    private data class Sample(
        val name: String,
        val note: String? = null,
    )

    @Test
    fun network_json_unknownFieldsAreIgnored() {
        val parsed = RetrofitFactory.json.decodeFromString<Sample>("""{"name":"a","extra":1}""")
        assertEquals(Sample("a"), parsed)
    }

    @Test
    fun network_json_nullsAreNotWritten() {
        assertFalse(RetrofitFactory.json.encodeToString(Sample("a")).contains("note"))
    }

    @Test
    fun network_retrofit_usesGivenBaseUrl() {
        val retrofit = RetrofitFactory.create("http://localhost:8080/", OkHttpClient())
        assertEquals("http://localhost:8080/", retrofit.baseUrl().toString())
    }
}
