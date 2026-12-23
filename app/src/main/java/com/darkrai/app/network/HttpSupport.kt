package com.darkrai.app.network

import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.TimeUnit

object HttpSupport {
    val jsonMediaType: MediaType = "application/json; charset=utf-8".toMediaType()
    val videoMediaType: MediaType = "video/mp4".toMediaType()

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

class StreamingFileRequestBody(
    private val file: File,
    private val contentType: MediaType,
    private val onProgress: ((Long, Long) -> Unit)? = null
) : RequestBody() {
    override fun contentType(): MediaType = contentType
    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val total = file.length().coerceAtLeast(1L)
        val buffer = ByteArray(64 * 1024)
        var sent = 0L
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                sink.write(buffer, 0, read)
                sent += read
                onProgress?.invoke(sent, total)
            }
        }
    }
}
