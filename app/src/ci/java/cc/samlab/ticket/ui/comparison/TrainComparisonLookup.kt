package cc.samlab.ticket.ui.comparison

import android.net.Uri
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal data class TrainComparisonStatus(
    val state: String,
    val date: String,
    val record: String,
    val source: String,
    val queryTrain: String,
    val dataset: String,
) {
    val missing get() = state == "missing"
    val inactive get() = state == "inactive"

    fun queryRoute(train: String): String? {
        if (date.isEmpty() || missing) return null
        val target = queryTrain.ifEmpty { train }
        return Uri.parse("/train").buildUpon()
            .appendQueryParameter("train", target)
            .appendQueryParameter("date", date)
            .appendQueryParameter("source", source)
            .apply { if (record.isNotEmpty() && record != target) appendQueryParameter("record", record) }
            .apply { if (dataset.isNotEmpty()) appendQueryParameter("dataset", dataset) }
            .build().toString()
    }
}

internal class TrainComparisonLookup(private val web: WebView) {
    var latest = emptyMap<String, TrainComparisonStatus>()
        private set
    private var sequence = 0
    private val pending = mutableMapOf<Int, CompletableDeferred<JSONObject>>()

    suspend fun load(trains: List<String>): Map<String, TrainComparisonStatus>? {
        val id = ++sequence
        val response = CompletableDeferred<JSONObject>()
        pending[id] = response
        val params = JSONObject().put("requestId", id).put("trains", JSONArray(trains))
        val result = try {
            web.evaluateJavascript(
                "window.dispatchEvent(new CustomEvent('crticket-train-comparison-request',{detail:$params}))",
                null,
            )
            withTimeoutOrNull(30_000) { response.await() }
        } finally {
            pending.remove(id)
        }?.optJSONObject("statuses") ?: return null
        return trains.mapNotNull { train ->
            val status = result.optJSONObject(train) ?: return@mapNotNull null
            train to TrainComparisonStatus(
                status.getString("state"), status.optString("date"), status.optString("record"),
                status.optString("source"),
                status.optString("queryTrain"),
                status.optString("dataset"),
            )
        }.toMap().also { latest = it }
    }

    fun receive(result: JSONObject) {
        val id = result.optString("id").removePrefix("train-comparison:").toIntOrNull() ?: return
        pending[id]?.complete(result)
    }
}
