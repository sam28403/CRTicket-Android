package cc.samlab.ticket.ui.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText

internal data class HistoryStation(
    val name: String,
    val abbreviation: String,
    val pinyin: String,
    val code: String,
) {
    constructor(row: org.json.JSONArray) : this(
        row.optString(0), row.optString(1), row.optString(2), row.optString(3),
    )

    fun matches(query: String) = name.contains(query) || code.equals(query, ignoreCase = true) ||
        abbreviation.contains(query, ignoreCase = true) || pinyin.contains(query, ignoreCase = true)
}

internal fun List<HistoryStation>.stationSuggestions(query: String): List<HistoryStation> {
    if (query.isBlank()) return emptyList()
    val matches = asSequence().filter { it.matches(query) }
    if (query.length != 3 || !query.all { it.lowercaseChar() in 'a'..'z' }) {
        return matches.take(8).toList()
    }
    // 三字母码可能与大量拼音片段重合，先保留所有精确匹配。
    val (exact, partial) = matches.partition { it.code.equals(query, ignoreCase = true) }
    return exact + partial.take((8 - exact.size).coerceAtLeast(0))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryStationField(
    draft: HistoryDraft,
    key: String,
    label: String,
    stations: List<HistoryStation>,
    enabled: Boolean,
) {
    val textResources = rememberAppText()
    var expanded by remember { mutableStateOf(false) }
    val query = draft.value(key)
    val suggestions = remember(stations, query) {
        stations.stationSuggestions(query)
    }
    ExposedDropdownMenuBox(expanded && suggestions.isNotEmpty(), { expanded = it && enabled }) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                draft.fields[key] = it
                expanded = true
            },
            label = { Text(label) },
            isError = draft.error(key) != null,
            supportingText = draft.error(key)?.let { message -> { Text(message) } },
            placeholder = { Text(textResources(R.string.station_search_hint)) },
            shape = MaterialTheme.shapes.large,
            enabled = enabled, singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                .testTag("history-field-$key"),
        )
        ExposedDropdownMenu(expanded && suggestions.isNotEmpty(), { expanded = false }) {
            suggestions.forEach { station ->
                DropdownMenuItem(
                    text = { Text(station.name) },
                    onClick = {
                        draft.fields[key] = station.name
                        expanded = false
                    },
                )
            }
        }
    }
}
