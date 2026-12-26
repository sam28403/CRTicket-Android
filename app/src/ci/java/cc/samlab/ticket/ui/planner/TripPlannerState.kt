package cc.samlab.ticket.ui.planner

import android.content.Context
import android.webkit.WebView
import androidx.compose.runtime.*
import cc.samlab.ticket.R
import cc.samlab.ticket.monitor.TicketMonitorClient
import cc.samlab.ticket.monitor.TicketMonitorConfig
import cc.samlab.ticket.network.NetworkFeatures
import kotlinx.coroutines.*
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

internal class PlannerStation {
    var name by mutableStateOf("")
        private set
    var code by mutableStateOf("")
        private set
    var suggestions by mutableStateOf(emptyList<String>())
        private set
    private var revision = 0

    fun edit(web: WebView, value: String, selected: Boolean = false) {
        name = value.take(30)
        suggestions = emptyList()
        code = ""
        val query = name.trim()
        val token = ++revision
        if (query.isEmpty()) return
        val argument = JSONObject.quote(query)
        web.evaluateJavascript("window.crticketPlannerStations?.($argument)") { raw ->
            if (token != revision) return@evaluateJavascript
            val result = runCatching { JSONObject(raw) }.getOrNull() ?: return@evaluateJavascript
            code = result.optString("code")
            val names = result.optJSONArray("names") ?: return@evaluateJavascript
            if (!selected) suggestions = List(names.length()) { names.getString(it) }
        }
    }
}

internal class TripPlannerState {
    val from = PlannerStation()
    val to = PlannerStation()
    var date by mutableStateOf(LocalDate.now(ZoneId.of("Asia/Shanghai")).toString())
    var page by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableIntStateOf(0)
    var rows by mutableStateOf(emptyList<JSONObject>())
        private set
    var departures by mutableStateOf(emptySet<String>())
    var arrivals by mutableStateOf(emptySet<String>())
    var types by mutableStateOf(PlannerTrainType.entries.toSet())
    val departureOptions get() = rows.map { it.getString("from") }.distinct()
    val arrivalOptions get() = rows.filter { it.getString("from") in departures }
        .map { it.getString("to") }.distinct()
    val results get() = rows.filter {
        it.getString("from") in departures &&
            it.getString("to") in arrivals &&
            PlannerTrainType.classify(it.optString("train")) in types
    }

    val ready get() = !loading && when (page) {
        0 -> from.code.isNotBlank()
        1 -> to.code.isNotBlank() && to.code != from.code
        2 -> NetworkFeatures.enabled
        3 -> departures.isNotEmpty()
        4 -> arrivals.isNotEmpty()
        5 -> types.isNotEmpty()
        else -> false
    }

    fun accept(trains: List<JSONObject>) {
        rows = trains
        departures = setOf(from.name.trim()).intersect(departureOptions.toSet())
        resetArrivals()
        page = 3
    }

    fun resetArrivals() {
        arrivals = setOf(to.name.trim()).intersect(arrivalOptions.toSet())
    }

    suspend fun search(context: Context) {
        if (!ready || page != 2) return
        loading = true
        error = 0
        try {
            val request = JSONObject().put("from", from.code).put("to", to.code).put("date", date)
            val config = try {
                TicketMonitorConfig.parse(request.toString(), context)
            } catch (_: IllegalArgumentException) {
                error = R.string.monitor_error_date_range
                return
            }
            val trains = withContext(Dispatchers.IO) {
                val data = TicketMonitorClient().query(config)
                List(data.length()) { data.getJSONObject(it) }
            }
            if (trains.isEmpty()) error = R.string.monitor_results_empty
            else accept(trains)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = R.string.train_comparison_error
        } finally {
            loading = false
        }
    }
}
