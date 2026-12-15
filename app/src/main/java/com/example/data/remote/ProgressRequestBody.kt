package com.example.data.remote

import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.InputStream

class ProgressRequestBody(
    private val contentType: MediaType?,
    private val contentLengthBytes: Long,
    private val inputStreamProvider: () -> InputStream?,
    private val onProgress: (Float) -> Unit
) : RequestBody() {

    override fun contentType(): MediaType? = contentType

    override fun contentLength(): Long = contentLengthBytes

    override fun writeTo(sink: BufferedSink) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var uploaded = 0L
        inputStreamProvider()?.use { stream ->
            var read: Int
            while (stream.read(buffer).also { read = it } != -1) {
                sink.write(buffer, 0, read)
                uploaded += read
                if (contentLengthBytes > 0) {
                    onProgress((uploaded.toFloat() / contentLengthBytes.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
        onProgress(1f)
    }
}
