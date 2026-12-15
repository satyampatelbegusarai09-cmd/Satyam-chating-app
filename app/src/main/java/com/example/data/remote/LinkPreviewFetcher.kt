package com.example.data.remote

import com.example.data.model.LinkPreviewData
import com.example.data.model.Validators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

object LinkPreviewFetcher {
    private val previewClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val ogTitleRegex = Regex(
        """<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val ogDescRegex = Regex(
        """<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val ogImageRegex = Regex(
        """<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val htmlTitleRegex = Regex(
        """<title[^>]*>([^<]+)</title>""",
        RegexOption.IGNORE_CASE
    )

    suspend fun fetchPreview(url: String): LinkPreviewData? = withContext(Dispatchers.IO) {
        if (!Validators.isSafeHttpUrl(url)) return@withContext null
        try {
            val uri = URI(url)
            val host = uri.host ?: return@withContext null
            // SSRF Defense: resolve DNS and reject loopback, private, link-local, or multicast targets
            val addresses = InetAddress.getAllByName(host)
            if (addresses.isEmpty() || addresses.any { isBlockedAddress(it) }) {
                return@withContext null
            }

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SatyamChatingLinkPreview/1.0")
                .get()
                .build()

            previewClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext LinkPreviewData(url, host, null, null)
                }
                val contentType = resp.header("Content-Type").orEmpty()
                if (!contentType.contains("text/html", ignoreCase = true)) {
                    return@withContext LinkPreviewData(url, host, null, null)
                }
                val source = resp.body?.source() ?: return@withContext LinkPreviewData(url, host, null, null)
                source.request(65_536L)
                val html = source.buffer.clone().readUtf8(minOf(source.buffer.size, 65_536L))

                val title = ogTitleRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                    ?: htmlTitleRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                    ?: host
                val desc = ogDescRegex.find(html)?.groupValues?.getOrNull(1)?.trim()?.take(240)
                val rawImg = ogImageRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                val safeImg = rawImg?.takeIf { Validators.isSafeHttpUrl(it) }

                LinkPreviewData(
                    url = url,
                    title = decodeBasicEntities(title).take(140),
                    description = desc?.let { decodeBasicEntities(it) },
                    thumbnailUrl = safeImg
                )
            }
        } catch (_: Exception) {
            val host = runCatching { URI(url).host }.getOrNull() ?: url
            LinkPreviewData(url = url, title = host, description = null, thumbnailUrl = null)
        }
    }

    private fun isBlockedAddress(addr: InetAddress): Boolean {
        return addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
    }

    private fun decodeBasicEntities(input: String): String =
        input.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
}
