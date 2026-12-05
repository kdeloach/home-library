package com.kdeloach.homelibrary.debug

import com.kdeloach.homelibrary.metadata.HttpGet
import com.kdeloach.homelibrary.metadata.HttpResponse

/** Logs each request's URL (keys redacted), status and response size. */
class LoggingHttpGet(private val delegate: HttpGet) : HttpGet {
    override suspend fun get(url: String, headers: Map<String, String>): HttpResponse {
        val safeUrl = redactUrl(url)
        DebugLog.d("GET $safeUrl")
        return try {
            delegate.get(url, headers).also { response ->
                DebugLog.d("-> HTTP ${response.code}, ${response.body.length} chars: ${response.body.take(300)}")
            }
        } catch (e: Exception) {
            DebugLog.e("-> failed: GET $safeUrl", e)
            throw e
        }
    }
}
