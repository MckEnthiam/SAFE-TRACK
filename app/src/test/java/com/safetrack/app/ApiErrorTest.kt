package com.safetrack.app

import com.safetrack.app.data.remote.dto.ApiError
import com.safetrack.app.data.remote.dto.ErrorBody
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiErrorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testApiErrorParsing() {
        val errorJson = """{"error": {"code": "AUTH_FAILED", "message": "Identifiants invalides"}}"""
        val parsed = json.decodeFromString<ApiError>(errorJson)
        assertEquals("AUTH_FAILED", parsed.error.code)
        assertEquals("Identifiants invalides", parsed.error.message)
    }

    @Test
    fun testApiErrorSerialization() {
        val error = ApiError(ErrorBody("RESOURCE_NOT_FOUND", "Alerte introuvable"))
        val serialized = json.encodeToString(ApiError.serializer(), error)
        val decoded = json.decodeFromString<ApiError>(serialized)
        assertEquals(error.error.code, decoded.error.code)
        assertEquals(error.error.message, decoded.error.message)
    }
}
