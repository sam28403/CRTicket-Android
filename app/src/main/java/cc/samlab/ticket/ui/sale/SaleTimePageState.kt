package cc.samlab.ticket.ui.sale

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

internal data class SaleResultsRequest(
    val station: String,
    val revision: Int,
    val date: LocalDate,
    val slot: ZonedDateTime?,
    val dayComplete: Boolean,
    val catalog: JSONObject,
    val schedule: Map<String, LocalTime>,
)

internal class SaleTimePageState : ViewModel() {
    var revision by mutableIntStateOf(0)
    var resultStation by mutableStateOf("")
        private set
    var rows by mutableStateOf<List<SaleTime>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf(false)
        private set
    var schedule by mutableStateOf<Map<String, LocalTime>>(emptyMap())
        private set
    private var loadedDate: LocalDate? = null
    private var scheduleJob: Job? = null
    private var searchJob: Job? = null
    private var lastRequest: SaleResultsRequest? = null

    fun prepare(date: LocalDate, source: SaleScheduleSource, requestCatalog: () -> Unit) {
        if (loadedDate == date) return
        loadedDate = date
        requestCatalog()
        scheduleJob?.cancel()
        scheduleJob = viewModelScope.launch {
            schedule = source.load()
            schedule = source.refresh()
        }
    }

    fun update(
        request: SaleResultsRequest,
        repository: SaleTimeRepository,
        stations: List<SaleStation>,
        stationMap: Map<String, SaleStation>,
        now: Instant,
    ) {
        if (request == lastRequest) return
        lastRequest = request
        searchJob?.cancel()
        val catalog = request.catalog
        val schedule = request.schedule
        if (request.dayComplete) {
            resultStation = ""
            rows = emptyList()
            loading = false
            error = false
            return
        }
        loading = true
        error = false
        if (schedule.isEmpty() || (!catalog.has("names") && request.station !in schedule)) {
            error = catalog.optBoolean("error")
            loading = !error
            return
        }
        if (request.station.isEmpty() && (catalog.optBoolean("loading") || catalog.optBoolean("error"))) {
            error = catalog.optBoolean("error")
            loading = !error
            return
        }
        searchJob = viewModelScope.launch {
            try {
                if (request.station.isNotEmpty()) {
                    rows = repository.search(request.station, stations, schedule).filter { it.name in stationMap }
                } else {
                    val counts = catalog.optJSONArray("stations") ?: JSONArray()
                    val traffic = List(counts.length()) {
                        counts.getJSONObject(it).let { row -> row.getString("station") to row.optInt("total") }
                    }.filter { it.first in stationMap && it.second > 0 }
                    rows = rankSaleSlot(traffic, schedule, now)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.w("SaleTimeQuery", "Unable to load sale times", failure)
                rows = emptyList()
                error = true
            }
            resultStation = request.station
            loading = false
        }
    }
}
