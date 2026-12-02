package com.gymapp.core.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ApiErrorParserTest {
    @Test
    fun `extracts fastapi detail string from http exception`() {
        val body = """{"detail":"Invalid email or password"}""".toResponseBody("application/json".toMediaType())
        val err = HttpException(Response.error<String>(401, body))
        assertEquals("Invalid email or password", ApiErrorParser.toUserMessage(err))
    }

    @Test
    fun `maps rate limit and 503 status codes gracefully`() {
        val rateBody = "".toResponseBody("text/plain".toMediaType())
        val rateErr = HttpException(Response.error<String>(429, rateBody))
        assertTrue(ApiErrorParser.toUserMessage(rateErr).contains("Too many requests", ignoreCase = true))

        val bootBody = "".toResponseBody("text/plain".toMediaType())
        val bootErr = HttpException(Response.error<String>(503, bootBody))
        assertTrue(ApiErrorParser.toUserMessage(bootErr).contains("503"))
    }

    @Test
    fun `maps network connectivity and timeout exceptions`() {
        assertTrue(
            ApiErrorParser.toUserMessage(UnknownHostException("offline"))
                .contains("internet", ignoreCase = true)
        )
        assertTrue(
            ApiErrorParser.toUserMessage(SocketTimeoutException("timeout"))
                .contains("timed out", ignoreCase = true)
        )
    }
}
