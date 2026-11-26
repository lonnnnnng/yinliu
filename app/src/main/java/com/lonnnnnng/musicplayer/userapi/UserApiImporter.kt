package com.lonnnnnng.musicplayer.userapi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class UserApiImporter(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val maxScriptChars: Int = 2 * 1024 * 1024,
) {
    suspend fun importFromUrl(
        url: String,
    ): UserApiScript = withContext(Dispatchers.IO) {
        val normalizedUrl = url.trim()
        requireHttpUrl(normalizedUrl, label = "Source URL")
        val body = downloadText(
            url = normalizedUrl,
            failureLabel = "Source download failed",
            maxChars = maxScriptChars,
            oversizedMessage = "Source script is too large",
        )
        UserApiParser.parse(body)
    }

    private fun downloadText(
        url: String,
        failureLabel: String,
        maxChars: Int,
        oversizedMessage: String,
    ): String {
        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            require(response.isSuccessful) {
                "$failureLabel: HTTP ${response.code}"
            }
            val body = response.body?.string().orEmpty()
            require(body.length <= maxChars) {
                oversizedMessage
            }
            return body
        }
    }

    companion object {
        private fun requireHttpUrl(
            url: String,
            label: String,
        ) {
            require(url.startsWith("http://") || url.startsWith("https://")) {
                "$label must be an http/https URL"
            }
        }
    }
}
