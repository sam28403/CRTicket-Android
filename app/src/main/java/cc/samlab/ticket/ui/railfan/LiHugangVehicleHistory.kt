package cc.samlab.ticket.ui.railfan

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object LiHugangVehicleHistory {
    private val baseUrl = "https://crh.lihugang.top/api/v2/history/".toHttpUrl()
    private val trainNumber = Regex("[A-Z][0-9]{1,4}")
    private val departureTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    suspend fun search(
        query: VehicleSearch,
        fetch: suspend (String) -> String?,
    ): VehicleHistoryPage {
        val candidates = if (query.byTrain) {
            listOf(query.keyword).filter(trainNumber::matches)
        } else {
            if (VehicleSearch.forVehicle(query.keyword) == null) return VehicleHistoryPage(emptyList())
            listOfNotNull(query.keyword, VehiclePhotoParser.searchKeyword(query.keyword)).distinct()
        }
        for (keyword in candidates) {
            val url = baseUrl.newBuilder()
                .addPathSegment(if (query.byTrain) "train" else "emu")
                .addPathSegment(keyword)
                .addQueryParameter("limit", "200")
                .build()
            val firstPage = fetch(url.toString()) ?: continue
            return completeDate(url, query.byTrain, parsePage(firstPage, query.byTrain), fetch)
        }
        return VehicleHistoryPage(emptyList())
    }

    suspend fun loadMore(
        continuation: Continuation,
        fetch: suspend (String) -> String?,
    ): VehicleHistoryPage {
        val (url, byTrain, cursor, buffered) = continuation
        val page = if (buffered.isEmpty()) fetchPage(url, byTrain, cursor, fetch)
            else HistoryPage(buffered, cursor)
        return completeDate(url, byTrain, page, fetch)
    }

    private suspend fun completeDate(
        url: HttpUrl,
        byTrain: Boolean,
        first: HistoryPage,
        fetch: suspend (String) -> String?,
    ): VehicleHistoryPage {
        val lastDay = first.rows.lastOrNull()?.day ?: return VehicleHistoryPage(emptyList())
        val lastServiceDay = LocalDate.parse(lastDay).toEpochDay()
        val rows = first.rows.toMutableList()
        var cursor = first.nextCursor
        var buffered = emptyList<VehicleHistory>()
        val visited = mutableSetOf<String>()
        // Keep all records of the boundary date together and save any older rows already fetched.
        while (cursor.substringBefore(':').toLongOrNull() == lastServiceDay) {
            if (!visited.add(cursor)) throw IOException("Repeated history cursor")
            val page = fetchPage(url, byTrain, cursor, fetch)
            val sameDay = page.rows.takeWhile { it.day == lastDay }
            rows += sameDay
            buffered = page.rows.drop(sameDay.size)
            cursor = page.nextCursor
        }
        val next = if (buffered.isNotEmpty() || cursor.isNotEmpty()) {
            Continuation(url, byTrain, cursor, buffered)
        } else null
        return VehicleHistoryPage(rows.distinct().sortedByDescending { it.date }, next)
    }

    private suspend fun fetchPage(
        url: HttpUrl,
        byTrain: Boolean,
        cursor: String,
        fetch: suspend (String) -> String?,
    ): HistoryPage {
        val nextUrl = url.newBuilder().addQueryParameter("cursor", cursor).build()
        val body = fetch(nextUrl.toString()) ?: throw IOException("Missing history page")
        return parsePage(body, byTrain)
    }

    private fun parsePage(body: String, byTrain: Boolean): HistoryPage {
        val response = JSONObject(body)
        if (!response.getBoolean("ok")) throw IOException("Li Hugang history query failed")
        val data = response.getJSONObject("data")
        val items = data.getJSONArray("items")
        val vehicles = data.optJSONObject("emuCodeMappings")
        val timetables = data.optJSONObject("timetableMappings")
        val rows = List(items.length()) { index ->
            val item = items.getJSONObject(index)
            val day = LocalDate.ofEpochDay(item.getLong("serviceDay"))
            val train = (if (byTrain) data else item).getJSONObject("trainCode")
            val vehicleId = (if (byTrain) item else data).getLong("emuId").toString()
            val vehicle = vehicles?.getString(vehicleId) ?: throw IOException("Missing vehicle mapping")
            val offset = timetables?.optJSONObject(item.optLong("timetableId").toString())
                ?.optLong("startOffset", -1L)
            val time = offset?.takeIf { it >= 0 }?.let {
                LocalTime.ofSecondOfDay(it % 86_400).format(departureTime)
            }
            VehicleHistory(
                vehicle,
                train.getString("prefix") + train.getInt("number"),
                if (time == null) day.toString() else "$day $time",
            )
        }
        return HistoryPage(rows, data.optString("nextCursor"))
    }

    private data class HistoryPage(val rows: List<VehicleHistory>, val nextCursor: String)

    internal data class Continuation(
        val url: HttpUrl,
        val byTrain: Boolean,
        val cursor: String,
        val buffered: List<VehicleHistory>,
    )
}
