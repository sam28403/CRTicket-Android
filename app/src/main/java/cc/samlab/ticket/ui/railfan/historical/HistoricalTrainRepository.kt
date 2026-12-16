package cc.samlab.ticket.ui.railfan.historical

import android.content.Context
import cc.samlab.ticket.network.awaitText
import cc.samlab.ticket.network.newHttpClientBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class HistoricalTrainRepository(context: Context) {
    private val preferences = context.getSharedPreferences("historical-timetables", Context.MODE_PRIVATE)

    suspend fun cachedVersions(): List<String> = withContext(Dispatchers.IO) {
        try {
            parseHistoricalVersions(JSONArray(preferences.getString("versions", "[]")))
        } catch (_: JSONException) {
            emptyList()
        }
    }

    suspend fun refreshVersions(): List<String> {
        val url = base.newBuilder().addPathSegment("versions").build()
        val body = client.awaitText(Request.Builder().url(url).build())
        return withContext(Dispatchers.IO) {
            val versions = parseHistoricalVersions(JSONArray(body))
            if (versions.isEmpty()) throw IOException("Missing timetable versions")
            preferences.edit().putString("versions", JSONArray(versions).toString()).apply()
            versions
        }
    }

    suspend fun query(train: String, version: String): HistoricalTimetable {
        val url = base.newBuilder()
            .addQueryParameter("trainNumber", train)
            .addQueryParameter("version", version)
            .build()
        val body = client.awaitText(Request.Builder().url(url).build())
        return withContext(Dispatchers.Default) { parseHistoricalTimetable(JSONObject(body), train) }
    }

    private companion object {
        val base = "https://api.raillog.top/api/train-timetables".toHttpUrl()
        val client = newHttpClientBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
