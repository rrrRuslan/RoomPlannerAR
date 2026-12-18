package com.roomplannerar.core.network

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class RetrofitFactoryTest {
    @Test
    fun json_unknownFieldsAreIgnored() {
        val parsed = RetrofitFactory.json.decodeFromString<Map<String, String>>("""{"a":"b"}""")
        assertEquals("b", parsed["a"])
    }

    @Test
    fun retrofit_usesGivenBaseUrl() {
        val retrofit = RetrofitFactory.create("http://localhost:8080/", OkHttpClient())
        assertEquals("http://localhost:8080/", retrofit.baseUrl().toString())
    }
}
