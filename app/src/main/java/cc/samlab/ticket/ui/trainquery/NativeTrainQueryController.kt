package cc.samlab.ticket.ui.trainquery

import android.webkit.WebView
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

class NativeTrainQueryController(
    private val activity: ComponentActivity,
    private val webView: WebView,
) {
    internal var state by mutableStateOf(JSONObject())
        private set
    var train by mutableStateOf("")
        private set
    var date by mutableStateOf("")
        private set
    private var closed = false
    private val snapshots = mutableStateMapOf<String, JSONObject>()

    internal fun stateFor(location: String): JSONObject = snapshots[location] ?: run {
        val uri = Uri.parse(location)
        val code = uri.getQueryParameter("train").orEmpty()
        JSONObject()
            .put("train", code)
            .put("date", uri.getQueryParameter("date") ?: date)
            .put("loading", code.isNotEmpty())
            .put("recommendationLoading", true)
            .put("offline", uri.getQueryParameter("source") == "llt")
    }

    fun edit(code: String = train, day: String = date) {
        train = code.uppercase(java.util.Locale.ROOT).take(40)
        date = day
        dispatch("edit")
    }

    fun dispatch(action: String, value: String = "") {
        val detail = JSONObject().put("action", action).put("train", train).put("date", date).put("value", value)
        webView.evaluateJavascript(
            "window.dispatchEvent(new CustomEvent('crticket-train-query-request',{detail:$detail}))",
            null,
        )
    }

    fun receive(payload: String) {
        if (payload.length > 2_000_000) return
        val data = runCatching { JSONObject(payload) }.getOrNull() ?: return
        activity.runOnUiThread {
            if (!closed) {
                // Form and tracking updates should preserve the map's zoom and selection.
                val location = data.optString("location")
                val previousRoute = snapshots[location]?.optJSONObject("route")
                if (previousRoute != null && previousRoute.toString() == data.optJSONObject("route")?.toString()) {
                    data.put("route", previousRoute)
                }
                state = data
                if (location.isNotEmpty()) {
                    snapshots[location] = data
                    if (snapshots.size > 16) {
                        snapshots.remove(snapshots.keys.first { it != location })
                    }
                }
                train = data.optString("train")
                date = data.optString("date")
            }
        }
    }

    fun close() {
        closed = true
        snapshots.clear()
    }
}
