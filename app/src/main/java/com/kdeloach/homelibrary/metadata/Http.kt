package com.kdeloach.homelibrary.metadata

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

data class HttpResponse(val code: Int, val body: String)

fun interface HttpGet {
    suspend fun get(url: String, headers: Map<String, String>): HttpResponse
}

/** Minimal GET using the platform HTTP stack. */
object UrlConnectionHttpGet : HttpGet {
    override suspend fun get(url: String, headers: Map<String, String>): HttpResponse =
        withContext(Dispatchers.IO) {
            val connection = URI(url).toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/json")
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                HttpResponse(code, body)
            } finally {
                connection.disconnect()
            }
        }
}
