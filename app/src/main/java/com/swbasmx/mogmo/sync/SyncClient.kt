package com.swbasmx.mogmo.sync

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

sealed class SyncResult {
    data class Ok(val revision: Long) : SyncResult()
    data class Conflict(val revision: Long, val payload: JSONObject?) : SyncResult()
    data class Failure(val message: String, val status: Int = 0) : SyncResult()
}

object SyncClient {
    // Local development: adb reverse tcp:8787 tcp:8787
    const val BASE_URL = "https://127.0.0.1:8787"

    fun requestCode(email: String): JSONObject {
        return post("/api/auth/request-code", JSONObject().put("email", email))
    }

    fun verify(email: String, code: String): JSONObject {
        return post("/api/auth/verify", JSONObject().put("email", email).put("code", code))
    }

    fun logout(token: String) {
        try {
            val connection = open("/api/auth/logout", "POST", token)
            write(connection, "{}")
            read(connection, connection.responseCode)
        } catch (_: Exception) {
        }
    }

    fun sync(token: String, baseRevision: Long, payload: JSONObject): SyncResult {
        return try {
            val connection = open("/api/sync", "PUT", token)
            val body = JSONObject()
                .put("baseRevision", baseRevision)
                .put("deviceId", "android")
                .put("payload", payload)
            write(connection, body.toString())
            val status = connection.responseCode
            val text = read(connection, status)
            if (status == HttpURLConnection.HTTP_CONFLICT) {
                val data = JSONObject(text)
                return SyncResult.Conflict(
                    data.optLong("revision", 0),
                    data.optJSONObject("payload")
                )
            }
            if (status !in 200..299) return SyncResult.Failure(text.take(300), status)
            SyncResult.Ok(JSONObject(text).optLong("revision", 0))
        } catch (e: Exception) {
            SyncResult.Failure(e.message ?: "network_error")
        }
    }

    fun fetchLatest(token: String): JSONObject {
        val connection = open("/api/sync", "GET", token)
        val status = connection.responseCode
        val text = read(connection, status)
        if (status !in 200..299) throw IOException(text.take(300))
        return JSONObject(text)
    }

    private fun post(path: String, body: JSONObject): JSONObject {
        val connection = open(path, "POST", null)
        write(connection, body.toString())
        val status = connection.responseCode
        val text = read(connection, status)
        if (status !in 200..299) throw IOException(text.take(300))
        return JSONObject(text)
    }

    private fun open(path: String, method: String, token: String?): HttpsURLConnection {
        val connection = URL(BASE_URL + path).openConnection() as HttpsURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("User-Agent", "Mogmo-Android")
        if (!token.isNullOrBlank()) {
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
        return connection
    }

    private fun write(connection: HttpsURLConnection, text: String) {
        connection.doOutput = true
        connection.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    private fun read(connection: HttpsURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }
}
