package com.gymapp.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Converts Retrofit, OkHttp, and network exceptions into user-friendly UI messages. */
object ApiErrorParser {
    private val lenientJson = Json { ignoreUnknownKeys = true }

    fun toUserMessage(err: Throwable, fallback: String = "Something went wrong. Please try again."): String {
        return when (err) {
            is HttpException -> parseHttpException(err, fallback)
            is UnknownHostException,
            is ConnectException -> "No internet connection or cloud server unreachable."
            is SocketTimeoutException -> "Cloud server timed out. If waking from sleep, tap retry in a few seconds."
            is SSLException -> "Secure HTTPS connection could not be verified."
            is IOException -> "Network error while contacting server. Check your internet connection."
            else -> err.message?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    private fun parseHttpException(err: HttpException, fallback: String): String {
        val code = err.code()
        val rawBody = runCatching { err.response()?.errorBody()?.string() }.getOrNull()
        val parsedDetail = rawBody?.let { extractFastApiDetail(it) }
        if (!parsedDetail.isNullOrBlank()) return parsedDetail

        return when (code) {
            401 -> "Session expired or invalid credentials. Please sign in again."
            403 -> "You do not have permission to perform this action."
            404 -> "Requested item was not found on the server."
            409 -> "Sync conflict detected with server data."
            422 -> "Please check your entered values and try again."
            429 -> "Too many requests. Please wait a moment and try again."
            in 500..599 -> "Cloud server is restarting or temporarily unavailable (HTTP $code). Please retry shortly."
            else -> fallback.ifBlank { "Server returned HTTP $code" }
        }
    }

    private fun extractFastApiDetail(rawBody: String): String? {
        return runCatching {
            val trimmed = rawBody.trim()
            if (!trimmed.startsWith("{")) return@runCatching null
            val root = lenientJson.parseToJsonElement(trimmed) as? JsonObject ?: return@runCatching null
            val detail = root["detail"] ?: return@runCatching null
            when (detail) {
                is JsonPrimitive -> detail.contentOrNull?.takeIf { it.isNotBlank() }
                is JsonArray -> {
                    val first = detail.firstOrNull() as? JsonObject
                    (first?.get("msg") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                }
                is JsonObject -> {
                    (detail["message"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                }
                else -> null
            }
        }.getOrNull()
    }
}
