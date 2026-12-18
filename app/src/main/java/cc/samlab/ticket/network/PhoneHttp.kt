package cc.samlab.ticket.network

import android.util.Base64
import android.webkit.CookieManager
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Request
import org.json.JSONObject

class PhoneHttp(
    private val worker: ExecutorService,
    private val callback: (String, String, JSONObject) -> Unit
) {
    private val timetableETag = Regex("\"[!#-~]{1,256}\"")
    private val client = newHttpClientBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val archiveClient = client.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
    private val calls = ConcurrentHashMap<String, Call>()
    private val active = ConcurrentHashMap.newKeySet<String>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()

    fun enqueue(id: String, method: String, address: String, body: String) {
        active.add(id)
        worker.execute {
            val result = JSONObject()
            try {
                val url = UpstreamPolicy.validate(address)
                val mobileTimetable = url.host == "mobile.12306.cn"
                require(method == if (mobileTimetable) "POST" else "GET") {
                    appString(R.string.network_error_read_only)
                }
                require(!cancelled.contains(id)) { appString(R.string.network_error_cancelled) }
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 CRTicketAndroid/3.0")
                    .header("Accept", "application/json,text/html,*/*")
                if (mobileTimetable) builder.post(mobileTrainTimetableForm(body))
                if (url.host.endsWith("12306.cn")) {
                    val referer = when {
                        url.encodedPath.startsWith("/otn/leftTicket") ->
                            "https://kyfw.12306.cn/otn/leftTicket/init"
                        url.encodedPath in setOf("/otn/czxx/init", "/otn/czxx/query") ->
                            "https://kyfw.12306.cn/otn/czxx/init"
                        else -> "https://kyfw.12306.cn/otn/queryTrainInfo/init"
                    }
                    builder.header("Referer", referer)
                }
                CookieManager.getInstance().getCookie(url.toString())?.let {
                    builder.header("Cookie", it)
                }
                val binary = url.encodedPath.endsWith(".db")
                // The bridge carries a single validator in its payload. GET has no HTTP body.
                if (url.encodedPath == "/an.db" && timetableETag.matches(body)) {
                    builder.header("If-None-Match", body)
                }
                val requestClient = if (binary) archiveClient else client
                val call = requestClient.newCall(builder.build())
                calls[id] = call
                if (cancelled.contains(id)) call.cancel()
                call.execute().use { response ->
                    response.headers.values("Set-Cookie").forEach {
                        CookieManager.getInstance().setCookie(url.toString(), it)
                    }
                    val maxBytes = if (binary) 16 * 1024 * 1024 else 4 * 1024 * 1024
                    val output = ByteArrayOutputStream()
                    response.body.byteStream().use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= maxBytes) { appString(R.string.network_error_response_size) }
                            output.write(buffer, 0, count)
                        }
                    }
                    val bytes = output.toByteArray()
                    result.put("status", response.code)
                    result.put("binary", binary)
                    if (url.encodedPath == "/an.db") {
                        response.header("ETag")?.takeIf(timetableETag::matches)?.let {
                            result.put("etag", it)
                        }
                    }
                    result.put("contentType", response.header("Content-Type"))
                    if (binary) {
                        // Keep each WebView callback well below Android IPC message limits.
                        var offset = 0
                        while (offset < bytes.size) {
                            require(!cancelled.contains(id)) { appString(R.string.network_error_cancelled) }
                            val length = minOf(384 * 1024, bytes.size - offset)
                            callback("crticketBinaryChunk", id, JSONObject().put(
                                "chunk", Base64.encodeToString(bytes, offset, length, Base64.NO_WRAP)
                            ))
                            offset += length
                        }
                        result.put("body", "")
                    } else {
                        result.put("body", bytes.toString(Charsets.UTF_8))
                    }
                }
            } catch (error: Exception) {
                result.put("status", 503)
                result.put("error", error.message ?: appString(R.string.network_error_connection))
                result.put("body", "")
            } finally {
                active.remove(id)
                calls.remove(id)
                cancelled.remove(id)
            }
            callback("crticketApiResult", id, result)
        }
    }

    fun cancel(id: String) {
        if (active.contains(id)) cancelled.add(id)
        calls[id]?.cancel()
    }

    fun close() {
        client.dispatcher.cancelAll()
    }
}
