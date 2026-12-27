package cc.samlab.ticket.web

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString
import java.io.ByteArrayInputStream

class LocalAssetClient(
    private val assets: AssetManager,
    private val onPageFinished: () -> Unit,
    private val openExternal: (Uri) -> Unit,
    private val toast: (String) -> Unit,
    private val onDocumentStarted: () -> Unit = {},
    private val allowTransport: Boolean = false,
    private val railwaySource: String? = null,
    private val onMapError: () -> Unit = {},
) : WebViewClient() {
    companion object {
        const val ORIGIN = "https://appassets.androidplatform.net"
        private val POLICY = listOf(
            "default-src 'self' data: blob:",
            "script-src 'self' 'unsafe-inline'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data: blob: ${MapResourcePolicy.TILE_ORIGIN}",
            "connect-src 'self' blob: data:",
            "frame-src 'none'",
            "object-src 'none'",
            "base-uri 'self'",
        ).joinToString("; ")

        fun isLocal(uri: Uri): Boolean = uri.scheme == "https" &&
            uri.host == "appassets.androidplatform.net" &&
            (uri.port == -1 || uri.port == 443)

        private fun errorResponse(status: Int, reason: String) = WebResourceResponse(
            "text/plain", "UTF-8", status, reason, emptyMap(),
            ByteArrayInputStream(reason.toByteArray()),
        )

        private fun mimeType(path: String) = when (path.substringAfterLast('.').lowercase()) {
            "html" -> "text/html"
            "js", "mjs" -> "application/javascript"
            "css" -> "text/css"
            "json", "geojson" -> "application/json"
            "ttf" -> "font/ttf"
            "woff2" -> "font/woff2"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            else -> "application/octet-stream"
        }
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        onDocumentStarted()
    }

    override fun onPageFinished(view: WebView, url: String) = onPageFinished()

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        if (!isLocal(request.url) && !cc.samlab.ticket.network.NetworkFeatures.isAllowed()) {
            return errorResponse(503, "Network disabled")
        }
        if (!request.isForMainFrame && request.method == "GET") {
            val url = request.url.toString()
            if (MapResourcePolicy.isTile(url)) return MapResources.load(view.context.cacheDir, url)
            if (allowTransport && MapResourcePolicy.isTransportResource(url)) {
                if (request.url.host == "www.openstreetmap.org" &&
                    request.url.path != "/export/embed.html" &&
                    request.url.path?.startsWith("/assets/") != true
                ) return null
                return MapResources.load(view.context.cacheDir, url, transport = true)
            }
            if (railwaySource != null) {
                val resource = MapResourcePolicy.railwayGateway(url, railwaySource)
                if (resource != null && MapResourcePolicy.isRailwayResource(resource, railwaySource)) {
                    return MapResources.load(view.context.cacheDir, resource)
                }
            }
        }
        if (!isLocal(request.url)) return errorResponse(403, "Forbidden")
        val path = request.url.path.orEmpty().removePrefix("/").ifEmpty { "index.html" }
        if (path.split('/').any { it == "." || it == ".." } || path.contains('\\')) {
            return errorResponse(403, "Forbidden")
        }
        return try {
            val stream = assets.open("web/$path")
            val cache = if (path.endsWith(".html")) "no-cache"
                else "public, max-age=31536000, immutable"
            WebResourceResponse(
                mimeType(path), "UTF-8", 200, "OK",
                mapOf(
                    "Cache-Control" to cache,
                    "X-Content-Type-Options" to "nosniff",
                    "Content-Security-Policy" to if (allowTransport) {
                        POLICY.replace("frame-src 'none'", "frame-src https://www.openstreetmap.org")
                            .replace("connect-src 'self' blob: data:",
                                "connect-src 'self' blob: data: https://www.openstreetmap.org https://api.thunderforest.com")
                    } else if (railwaySource != null) {
                        POLICY.replace("connect-src 'self' blob: data:",
                            "connect-src 'self' blob: data: https://tile.openstreetmap.org") +
                            "; worker-src 'self' blob:"
                    } else POLICY,
                ),
                stream,
            )
        } catch (_: Exception) {
            errorResponse(404, "Not Found")
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (isLocal(request.url)) return false
        if (allowTransport && !request.isForMainFrame &&
            request.url.host == "www.openstreetmap.org" &&
            request.url.path == "/export/embed.html" &&
            MapResourcePolicy.isTransportResource(request.url.toString())) return false
        if (request.isForMainFrame && request.url.scheme in setOf("https", "http")) {
            openExternal(request.url)
        }
        return true
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        if (request.isForMainFrame) toast(appString(R.string.web_error_page_load))
        if (allowTransport && MapResourcePolicy.isTransportResource(request.url.toString())) onMapError()
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
    ) {
        if (allowTransport && MapResourcePolicy.isTransportResource(request.url.toString()) &&
            errorResponse.statusCode >= 400) onMapError()
    }
}
