package cc.samlab.ticket.ui.railfan

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class LineQueryRepository(context: Context) {
    private val assets = context.assets

    suspend fun catalog(): List<String> = withContext(Dispatchers.IO) {
        loadLines().keys.toList()
    }

    suspend fun stops(line: String): List<RailwayLineStop> = withContext(Dispatchers.IO) {
        loadLines().getValue(railwayLineAliases[line] ?: line)
    }

    private fun loadLines(): Map<String, List<RailwayLineStop>> = synchronized(cacheLock) {
        cachedLines ?: assets.open("llt-railway-lines.json").bufferedReader().use { reader ->
            val lines = JSONObject(reader.readText())
            lines.keys().asSequence().associateWith { name ->
                val stops = lines.getJSONArray(name)
                List(stops.length()) { index ->
                    val stop = stops.getJSONArray(index)
                    RailwayLineStop(stop.getString(0), stop.getInt(1).toString())
                }
            }.also { cachedLines = it }
        }
    }

    private companion object {
        val cacheLock = Any()
        var cachedLines: Map<String, List<RailwayLineStop>>? = null
    }
}
