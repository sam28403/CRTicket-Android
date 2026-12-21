package cc.samlab.ticket.announcement

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.samlab.ticket.network.newHttpClientBuilder
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request

internal data class Announcement(val body: String, val muted: Boolean = false) {
    val automatic get() = body.isNotBlank() && !muted

    fun updated(markdown: String): Announcement {
        val normalized = normalize(markdown)
        return if (body == normalized) this else Announcement(normalized)
    }
}

private fun normalize(text: String) = text.replace("\r\n", "\n").replace('\r', '\n').trim()

internal object Announcements {
    private const val URL =
        "https://raw.githubusercontent.com/sam28403/CRTicket-Android/master/Announcement.md"
    private val client by lazy {
        newHttpClientBuilder().followRedirects(false).callTimeout(15, TimeUnit.SECONDS).build()
    }
    private val lock = Mutex()
    private var loaded = false
    var enabled = false
        private set
    var current by mutableStateOf(Announcement(""))
        private set

    private fun preferences(context: Context) =
        context.getSharedPreferences("announcement", Context.MODE_PRIVATE)

    @Synchronized
    fun load(context: Context): Announcement {
        if (loaded) return current
        val prefs = preferences(context)
        val bundled = try {
            context.assets.open("Announcement.md").bufferedReader().use { normalize(it.readText()) }
        } catch (_: IOException) {
            ""
        }
        enabled = bundled.isNotEmpty()
        if (!enabled) {
            prefs.edit().clear().apply()
            current = Announcement("")
            announceChange(context, "")
            loaded = true
            return current
        }
        val previous = prefs.getString("body", null)
        current = Announcement(previous.orEmpty(), prefs.getBoolean("muted", false))
        loaded = true
        if (prefs.getString("bundled", null) != bundled) {
            prefs.edit().putString("bundled", bundled).apply()
            publish(context, bundled, previous != null)
        }
        return current
    }

    @Synchronized
    fun mute(context: Context, shown: Announcement, value: Boolean) {
        if (shown != current) return
        current = shown.copy(muted = value)
        preferences(context).edit().putBoolean("muted", value).apply()
    }

    @Synchronized
    private fun publish(context: Context, body: String, notify: Boolean = true) {
        val next = current.updated(body)
        if (current == next) return
        current = next
        preferences(context).edit().putString("body", next.body).putBoolean("muted", false).apply()
        if (notify) announceChange(context, next.body)
    }

    suspend fun refresh(context: Context) = lock.withLock {
        load(context)
        if (!enabled) return@withLock
        try {
            client.newCall(Request.Builder().url(URL).build()).execute().use { response ->
                val prefs = preferences(context)
                // An unpublished bundled notice can precede its first upload.
                if (response.code == 404 && prefs.getBoolean("synced", false)) {
                    publish(context, "")
                    return@use
                }
                if (response.code != 200 || response.body.contentType()?.subtype == "html") return@use
                val source = response.body.source()
                if (!source.request(512L * 1024 + 1)) {
                    publish(context, source.readUtf8())
                    prefs.edit().putBoolean("synced", true).apply()
                }
            }
        } catch (_: IOException) {
            // Keep the last successful copy offline.
        }
    }
}
