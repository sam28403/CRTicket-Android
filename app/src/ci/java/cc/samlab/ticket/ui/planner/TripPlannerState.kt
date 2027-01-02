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

internal const val QUESTIONS = 7

internal class TripPlannerState {
    val from = PlannerStation()
    val to = PlannerStation()
    var date by mutableStateOf(LocalDate.now(ZoneId.of("Asia/Shanghai")).toString())
    private val history = ArrayDeque<Int>()
    var page by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
    var error by mutableIntStateOf(0)
    private var rows by mutableStateOf(emptyList<JSONObject>())
    var departures by mutableStateOf(emptySet<String>())
        private set
    var arrivals by mutableStateOf(emptySet<String>())
        private set
    var types by mutableStateOf(emptySet<PlannerTrainType>())
    var acceptNight by mutableStateOf<Boolean?>(null)
    val night get() = PlannerNight(from.code, to.code)
    val departureOptions get() = rows.map { it.getString("from") }.distinct()
    val arrivalOptions get() = rows.filter { it.getString("from") in departures }
        .map { it.getString("to") }.distinct()
    val typeOptions: List<PlannerTrainType> get() {
        val available = stationMatches.mapNotNull { PlannerTrainType.classify(it.optString("train")) }.toSet()
        return PlannerTrainType.entries.filter { it in available }
    }

    private val stationMatches get() = rows.filter {
        it.getString("from") in departures && it.getString("to") in arrivals
    }

    private val typeMatches get() = stationMatches.filter {
        PlannerTrainType.classify(it.optString("train")) in types
    }

    private fun PlannerNight.isDaytime(row: JSONObject) =
        allows(row.getString("departure"), row.getString("arrival"))

    val results: List<JSONObject> get() {
        val hours = night
        return if (acceptNight == true) typeMatches else typeMatches.filter { hours.isDaytime(it) }
    }

    val ready get() = !loading && when (page) {
        0 -> from.code.isNotBlank()
        1 -> to.code.isNotBlank() && to.code != from.code
        2 -> NetworkFeatures.enabled
        3 -> departures.isNotEmpty()
        4 -> arrivals.isNotEmpty()
        5 -> types.isNotEmpty()
        6 -> acceptNight != null
        else -> false
    }

    fun accept(trains: List<JSONObject>) {
        rows = trains.filter { PlannerTrainType.classify(it.optString("train")) != null }
        acceptNight = null
        chooseDepartures(initialStations(departureOptions, from.name))
        advance(3)
    }

    private fun initialStations(options: List<String>, preferred: String): Set<String> {
        val name = options.singleOrNull() ?: preferred.trim()
        return if (name in options) setOf(name) else emptySet()
    }

    fun chooseDepartures(selection: Set<String>) {
        departures = selection
        chooseArrivals(initialStations(arrivalOptions, to.name))
    }

    fun chooseArrivals(selection: Set<String>) {
        arrivals = selection
        types = typeOptions.toSet()
    }

    fun next() {
        if (ready && page != 2) advance(page + 1)
    }

    private fun advance(start: Int) {
        history.addLast(page)
        var target = start
        while (target in 3..5) {
            val count = when (target) {
                3 -> departureOptions.size
                4 -> arrivalOptions.size
                else -> typeOptions.size
            }
            if (count == 0) {
                page = QUESTIONS
                return
            }
            if (count > 1) break
            target++
        }
        if (target == 6) {
            val hours = night
            if (typeMatches.all { hours.isDaytime(it) }) target = QUESTIONS
        }
        page = target
    }

    fun previous() {
        if (!loading && history.isNotEmpty()) page = history.removeLast()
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
            accept(trains)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = R.string.trip_planner_load_error
        } finally {
            loading = false
        }
    }
}
