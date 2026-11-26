package com.lonnnnnng.musicplayer.userapi

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
internal data class UserApiHttpRequest(
    val id: Long,
    val url: String,
    val options: UserApiHttpOptions = UserApiHttpOptions(),
)

@Serializable
internal data class UserApiHttpOptions(
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: JsonElement? = null,
    val bodyBase64: String? = null,
    val form: JsonObject? = null,
    val formData: JsonObject? = null,
    val timeout: Long? = null,
    val binary: Boolean = false,
)

@Serializable
internal data class UserApiHttpResponse(
    val statusCode: Int,
    val statusMessage: String,
    val headers: Map<String, String>,
    val bodyText: String? = null,
    val bodyBase64: String? = null,
)

internal class UserApiHttpBridge(private val client: OkHttpClient) {
    fun newCall(payload: UserApiHttpRequest): Call {
        val options = payload.options
        val builder = Request.Builder().url(payload.url)
        require(builder.build().url.scheme in setOf("http", "https")) { "Only http/https requests are allowed" }
        options.headers.forEach { (key, value) -> builder.header(key, value) }
        val method = options.method.uppercase()
        val contentType = options.headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
        val body = requestBody(options, contentType)
        builder.method(method, when (method) {
            "GET", "HEAD" -> null
            "POST", "PUT", "PATCH", "PROPPATCH", "REPORT" -> body ?: ByteArray(0).toRequestBody(null)
            else -> body
        })
        // long: 脚本 timeout 是整次请求的期限，包含 DNS、连接、重定向和读取；不是只等待首字节。
        val timeout = options.timeout?.takeIf { it > 0 }?.coerceAtMost(60_000) ?: 20_000
        return client.newCall(builder.build()).apply { timeout().timeout(timeout, TimeUnit.MILLISECONDS) }
    }

    fun readResponse(response: Response, binary: Boolean): UserApiHttpResponse = response.use {
        val body = response.body
        if ((body?.contentLength() ?: 0) > maxResponseBytes) throw IOException("HTTP response exceeds 16 MiB")
        val bytes = ByteArrayOutputStream().use { output ->
            body?.byteStream()?.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size().toLong() + count > maxResponseBytes) throw IOException("HTTP response exceeds 16 MiB")
                    output.write(buffer, 0, count)
                }
            }
            output.toByteArray()
        }
        UserApiHttpResponse(
            statusCode = response.code,
            statusMessage = response.message,
            headers = response.headers.toMap(),
            bodyText = if (binary) null else bytes.toString(body?.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8),
            bodyBase64 = if (binary) UserApiBinaryCodec.encode(bytes, "base64") else null,
        )
    }

    private fun requestBody(options: UserApiHttpOptions, contentType: String?): RequestBody? {
        options.bodyBase64?.let { return UserApiBinaryCodec.decode(it, "base64").toRequestBody(contentType?.toMediaTypeOrNull()) }
        options.body?.takeUnless { it is JsonNull }?.let {
            val text = if (it is JsonPrimitive && it.isString) it.content else it.toString()
            val type = contentType ?: if (it is JsonPrimitive && it.isString) null else "application/json"
            return text.toRequestBody(type?.toMediaTypeOrNull())
        }
        options.form?.let { form ->
            return FormBody.Builder().apply { form.forEach { (key, value) -> add(key, value.formValue()) } }.build()
        }
        options.formData?.let { form ->
            return MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                form.forEach { (key, value) -> addFormDataPart(key, value.formValue()) }
            }.build()
        }
        return null
    }

    private fun JsonElement.formValue(): String = (this as? JsonPrimitive)?.contentOrNull ?: toString()

    private companion object {
        const val maxResponseBytes = 16 * 1024 * 1024L
    }
}
