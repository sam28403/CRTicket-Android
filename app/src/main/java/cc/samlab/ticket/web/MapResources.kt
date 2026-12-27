package cc.samlab.ticket.web

import android.webkit.WebResourceResponse
import cc.samlab.ticket.network.newHttpClientBuilder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Request

/** Official public map data only; no cookies, credentials or native bridge. */
internal object MapResources {
    private val client = newHttpClientBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun load(cacheDir: File, url: String, transport: Boolean = false): WebResourceResponse? {
        return try {
            val resource = MapDiskCache.load(cacheDir, url) { download(url, transport) }
            WebResourceResponse(
                resource.mime, "UTF-8", 200, "OK",
                resource.headers, ByteArrayInputStream(resource.bytes),
            )
        } catch (error: Exception) {
            val reason = if (error is IllegalArgumentException) error.message else error.javaClass.simpleName
            android.util.Log.w("CRTicketMap", "Resource unavailable: $reason")
            // Let Chromium handle redirects and unsupported embedded resources.
            if (transport) null else WebResourceResponse(
                "text/plain", "UTF-8", 502, "Map resource unavailable",
                mapOf("Access-Control-Allow-Origin" to LocalAssetClient.ORIGIN),
                ByteArrayInputStream(ByteArray(0)),
            )
        }
    }

    private fun download(url: String, transport: Boolean): MapResource {
        val request = Request.Builder().url(url)
            .header("User-Agent", "CRTicketAndroid/${cc.samlab.ticket.BuildConfig.VERSION_NAME}")
            .header("Referer", if (transport) "https://www.openstreetmap.org/"
                else LocalAssetClient.ORIGIN + "/")
            .build()
        client.newCall(request).execute().use { response ->
            require(response.isSuccessful) { "HTTP ${response.code} from ${request.url.host}" }
            val mime = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                ?: "application/octet-stream"
            val headers = mutableMapOf("Cache-Control" to "no-store")
            if (transport) {
                for (name in listOf(
                    "Access-Control-Allow-Origin", "Content-Security-Policy", "X-Frame-Options",
                    "X-Content-Type-Options", "Referrer-Policy", "Cross-Origin-Resource-Policy",
                )) response.header(name)?.let { headers[name] = it }
                if (mime == "text/html") require(request.url.encodedPath == "/export/embed.html")
            } else {
                require("javascript" !in mime && "html" !in mime)
                if (MapResourcePolicy.isTile(url)) require(mime.startsWith("image/"))
                headers["Access-Control-Allow-Origin"] = LocalAssetClient.ORIGIN
            }
            val source = response.body.source()
            require(!source.request(MapDiskCache.MAX_BYTES + 1L)) { "Oversized map resource" }
            val bytes = source.readByteArray()
            // Empty vector tiles are valid responses, but are never persisted.
            if (transport || MapResourcePolicy.isTile(url)) require(bytes.isNotEmpty())
            return MapResource(mime, headers, bytes)
        }
    }
}
